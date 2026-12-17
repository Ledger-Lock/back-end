package tech.eyadsharkawy.ledgerlock.catalog;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.BillerDto;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.BillerUpsert;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.FieldDto;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.ServiceDto;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.ServiceRules;

/** Application service for browsing active billers and managing catalog configuration. */
@Service
public class BillerCatalogService {

  private static final Logger log = LoggerFactory.getLogger(BillerCatalogService.class);
  private static final String BILLER_NOT_FOUND_PREFIX = "Biller not found: ";

  private final BillerRepository billerRepository;
  private final BillerRulesLoader rulesLoader;
  private final Clock clock;
  private final ConcurrentMap<String, ServiceRules> rulesCache = new ConcurrentHashMap<>();

  BillerCatalogService(
      BillerRepository billerRepository, BillerRulesLoader rulesLoader, Clock clock) {
    this.billerRepository = billerRepository;
    this.rulesLoader = rulesLoader;
    this.clock = clock;
  }

  /** Lists all active billers and their active services for customer selection. */
  @Transactional(readOnly = true)
  public List<BillerDto> listActive() {
    return billerRepository.findByActiveTrueOrderByCode().stream()
        .map(biller -> toDto(biller, true))
        .toList();
  }

  /** Returns an active biller and its active services, or throws if missing/disabled. */
  @Transactional(readOnly = true)
  public BillerDto getActive(String code) {
    BillerEntity biller = find(code);
    if (!biller.active()) {
      throw new BillerNotFoundException(BILLER_NOT_FOUND_PREFIX + code);
    }
    return toDto(biller, true);
  }

  /** Lists all billers (including disabled ones) for admin management. */
  @Transactional(readOnly = true)
  public List<BillerDto> listAll() {
    return billerRepository.findAllByOrderByCode().stream()
        .map(biller -> toDto(biller, false))
        .toList();
  }

  /** Returns any biller by code for admin inspection. */
  @Transactional(readOnly = true)
  public BillerDto get(String code) {
    return toDto(find(code), false);
  }

  /** Creates a new biller in the catalog. */
  @Transactional
  public BillerDto create(BillerUpsert request) {
    String code = normalize(request.code());
    if (billerRepository.existsByCode(code)) {
      throw new BillerValidationException("Biller already exists: " + code);
    }
    BillerEntity biller =
        billerRepository.save(
            new BillerEntity(code, request.name().trim(), request.protocol(), clock));
    rulesCache.clear();
    log.info("Admin created biller {} (id={})", biller.code(), biller.id());
    return toDto(biller, false);
  }

  /** Updates an existing biller's display name and protocol. */
  @Transactional
  public BillerDto update(String code, BillerUpsert request) {
    BillerEntity biller = find(code);
    biller.setName(request.name().trim());
    biller.setProtocol(request.protocol());
    biller.touch(clock);
    rulesCache.clear();
    log.info("Admin updated biller {} (id={})", biller.code(), biller.id());
    return toDto(biller, false);
  }

  /** Enables or disables a biller. */
  @Transactional
  public BillerDto setActive(String code, boolean active) {
    BillerEntity biller = find(code);
    biller.setActive(active);
    biller.touch(clock);
    rulesCache.clear();
    log.info(
        "Admin {} biller {} (id={})", active ? "enabled" : "disabled", biller.code(), biller.id());
    return toDto(biller, false);
  }

  /** Adds a new service offering and its input field schema to a biller. */
  @Transactional
  public ServiceDto addService(String billerCode, ServiceDto request) {
    BillerEntity biller = find(billerCode);
    String serviceCode = normalize(request.code());
    if (biller.services().stream().anyMatch(s -> s.serviceCode().equals(serviceCode))) {
      throw new BillerValidationException("Service already exists: " + serviceCode);
    }
    BigDecimal minAmount = scaleMoney(request.minAmount());
    BigDecimal maxAmount = scaleMoney(request.maxAmount());
    checkAmounts(minAmount, maxAmount);
    boolean active = request.active() == null || request.active();
    BillerServiceEntity service =
        new BillerServiceEntity(
            biller, serviceCode, request.name().trim(), minAmount, maxAmount, active);
    applyFields(service, request.fields());
    biller.services().add(service);
    biller.touch(clock);
    billerRepository.flush();
    rulesCache.clear();
    log.info(
        "Admin added service {} to biller {} (serviceId={})",
        serviceCode,
        biller.code(),
        service.id());
    return toDto(service);
  }

  /** Updates an existing service's name, amount bounds, status, or input fields. */
  @Transactional
  public ServiceDto updateService(String billerCode, String serviceCode, ServiceDto request) {
    BillerEntity biller = find(billerCode);
    BillerServiceEntity service = findService(biller, serviceCode);
    BigDecimal minAmount = scaleMoney(request.minAmount());
    BigDecimal maxAmount = scaleMoney(request.maxAmount());
    checkAmounts(minAmount, maxAmount);
    service.setName(request.name().trim());
    service.setMinAmount(minAmount);
    service.setMaxAmount(maxAmount);
    if (request.active() != null) {
      service.setActive(request.active());
    }
    if (request.fields() != null) {
      service.fields().clear();
      billerRepository.flush();
      applyFields(service, request.fields());
    }
    biller.touch(clock);
    rulesCache.clear();
    log.info(
        "Admin updated service {} on biller {} (serviceId={})",
        service.serviceCode(),
        biller.code(),
        service.id());
    return toDto(service);
  }

  /** Returns detached validation rules for one biller service for the integration layer. */
  public ServiceRules rules(String billerCode, String serviceCode) {
    String key = normalize(billerCode) + ":" + normalize(serviceCode);
    return rulesCache.computeIfAbsent(key, _ -> rulesLoader.load(billerCode, serviceCode));
  }

  private BillerEntity find(String code) {
    return findInRepository(billerRepository, code);
  }

  static BillerEntity findInRepository(BillerRepository billerRepository, String code) {
    return billerRepository
        .findByCode(normalize(code))
        .orElseThrow(() -> new BillerNotFoundException(BILLER_NOT_FOUND_PREFIX + code));
  }

  static BillerServiceEntity findService(BillerEntity biller, String serviceCode) {
    String normalized = normalize(serviceCode);
    return biller.services().stream()
        .filter(service -> service.serviceCode().equals(normalized))
        .findFirst()
        .orElseThrow(
            () ->
                new BillerNotFoundException(
                    "Service " + serviceCode + " not found for biller " + biller.code()));
  }

  private static String normalize(String code) {
    return code == null ? "" : code.trim().toUpperCase();
  }

  private static BigDecimal scaleMoney(BigDecimal amount) {
    return amount.setScale(2, RoundingMode.HALF_UP);
  }

  private static void checkAmounts(BigDecimal min, BigDecimal max) {
    if (min.compareTo(max) > 0) {
      throw new BillerValidationException("minAmount must not exceed maxAmount");
    }
  }

  private static void applyFields(BillerServiceEntity service, List<FieldDto> fields) {
    if (fields == null) {
      return;
    }
    for (FieldDto field : fields) {
      service
          .fields()
          .add(
              new BillerInputFieldEntity(
                  service, field.name(), field.label(), field.pattern(), field.required()));
    }
  }

  static List<FieldDto> toFieldDtos(BillerServiceEntity service) {
    return service.fields().stream()
        .map(field -> new FieldDto(field.name(), field.label(), field.pattern(), field.required()))
        .toList();
  }

  private static ServiceDto toDto(BillerServiceEntity service) {
    return new ServiceDto(
        service.serviceCode(),
        service.name(),
        service.minAmount(),
        service.maxAmount(),
        service.active(),
        toFieldDtos(service));
  }

  private static BillerDto toDto(BillerEntity biller, boolean onlyActiveServices) {
    List<ServiceDto> services =
        biller.services().stream()
            .filter(service -> !onlyActiveServices || service.active())
            .map(BillerCatalogService::toDto)
            .toList();
    return new BillerDto(
        biller.id(), biller.code(), biller.name(), biller.protocol(), biller.active(), services);
  }
}
