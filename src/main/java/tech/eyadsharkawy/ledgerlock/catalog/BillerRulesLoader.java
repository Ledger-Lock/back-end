package tech.eyadsharkawy.ledgerlock.catalog;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.BillerSummary;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.ServiceRules;

@Component
class BillerRulesLoader {

  private final BillerRepository billerRepository;

  BillerRulesLoader(BillerRepository billerRepository) {
    this.billerRepository = billerRepository;
  }

  @Transactional(readOnly = true)
  ServiceRules load(String billerCode, String serviceCode) {
    BillerEntity biller = BillerCatalogService.findInRepository(billerRepository, billerCode);
    BillerServiceEntity service = BillerCatalogService.findService(biller, serviceCode);
    return new ServiceRules(
        service.id(),
        new BillerSummary(biller.code(), biller.protocol(), biller.active()),
        service.serviceCode(),
        service.active(),
        service.minAmount(),
        service.maxAmount(),
        BillerCatalogService.toFieldDtos(service));
  }
}
