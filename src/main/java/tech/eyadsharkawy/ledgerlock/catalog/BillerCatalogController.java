package tech.eyadsharkawy.ledgerlock.catalog;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.BillerDto;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.BillerUpsert;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.ServiceDto;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Biller Catalog")
class BillerCatalogController {

  private final BillerCatalogService service;

  BillerCatalogController(BillerCatalogService service) {
    this.service = service;
  }

  @GetMapping("/billers")
  List<BillerDto> list() {
    return service.listActive();
  }

  @GetMapping("/billers/{code}")
  BillerDto get(@PathVariable String code) {
    return service.getActive(code);
  }

  @GetMapping("/billers/{code}/services")
  List<ServiceDto> services(@PathVariable String code) {
    return service.getActive(code).services();
  }

  @GetMapping("/admin/billers")
  List<BillerDto> listAll() {
    return service.listAll();
  }

  @GetMapping("/admin/billers/{code}")
  BillerDto adminGet(@PathVariable String code) {
    return service.get(code);
  }

  @PostMapping("/admin/billers")
  @ResponseStatus(HttpStatus.CREATED)
  BillerDto create(@Valid @RequestBody BillerUpsert request) {
    return service.create(request);
  }

  @PutMapping("/admin/billers/{code}")
  BillerDto update(@PathVariable String code, @Valid @RequestBody BillerUpsert request) {
    return service.update(code, request);
  }

  @PostMapping("/admin/billers/{code}/enable")
  BillerDto enable(@PathVariable String code) {
    return service.setActive(code, true);
  }

  @PostMapping("/admin/billers/{code}/disable")
  BillerDto disable(@PathVariable String code) {
    return service.setActive(code, false);
  }

  @PostMapping("/admin/billers/{code}/services")
  @ResponseStatus(HttpStatus.CREATED)
  ServiceDto addService(@PathVariable String code, @Valid @RequestBody ServiceDto request) {
    return service.addService(code, request);
  }

  @PutMapping("/admin/billers/{code}/services/{serviceCode}")
  ServiceDto updateService(
      @PathVariable String code,
      @PathVariable String serviceCode,
      @Valid @RequestBody ServiceDto request) {
    return service.updateService(code, serviceCode, request);
  }
}
