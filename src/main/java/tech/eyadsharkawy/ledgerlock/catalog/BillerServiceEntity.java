package tech.eyadsharkawy.ledgerlock.catalog;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "biller_services")
class BillerServiceEntity {

  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "biller_id", nullable = false)
  private BillerEntity biller;

  @Column(name = "service_code", nullable = false, length = 40)
  private String serviceCode;

  @Column(nullable = false, length = 100)
  private String name;

  @Column(nullable = false, length = 32)
  private String category;

  @Column(name = "min_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal minAmount;

  @Column(name = "max_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal maxAmount;

  @Column(nullable = false)
  private boolean active = true;

  @OneToMany(mappedBy = "service", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("name ASC")
  private List<BillerInputFieldEntity> fields = new ArrayList<>();

  protected BillerServiceEntity() {}

  BillerServiceEntity(
      BillerEntity biller,
      String serviceCode,
      String name,
      BigDecimal minAmount,
      BigDecimal maxAmount,
      boolean active) {
    this.id = UUID.randomUUID();
    this.biller = biller;
    this.serviceCode = serviceCode;
    this.name = name;
    this.category = serviceCode;
    this.minAmount = minAmount;
    this.maxAmount = maxAmount;
    this.active = active;
  }

  UUID id() {
    return id;
  }

  BillerEntity biller() {
    return biller;
  }

  String serviceCode() {
    return serviceCode;
  }

  String name() {
    return name;
  }

  void setName(String name) {
    this.name = name;
  }

  BigDecimal minAmount() {
    return minAmount;
  }

  void setMinAmount(BigDecimal minAmount) {
    this.minAmount = minAmount;
  }

  BigDecimal maxAmount() {
    return maxAmount;
  }

  void setMaxAmount(BigDecimal maxAmount) {
    this.maxAmount = maxAmount;
  }

  boolean active() {
    return active;
  }

  void setActive(boolean active) {
    this.active = active;
  }

  List<BillerInputFieldEntity> fields() {
    return fields;
  }
}
