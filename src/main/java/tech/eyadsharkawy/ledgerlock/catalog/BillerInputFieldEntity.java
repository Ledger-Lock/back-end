package tech.eyadsharkawy.ledgerlock.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "biller_input_fields")
class BillerInputFieldEntity {

  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "service_id", nullable = false)
  private BillerServiceEntity service;

  @Column(nullable = false, length = 50)
  private String name;

  @Column(nullable = false, length = 100)
  private String label;

  @Column(length = 200)
  private String pattern;

  @Column(nullable = false)
  private boolean required = true;

  protected BillerInputFieldEntity() {}

  BillerInputFieldEntity(
      BillerServiceEntity service, String name, String label, String pattern, boolean required) {
    this.id = UUID.randomUUID();
    this.service = service;
    this.name = name;
    this.label = label;
    this.pattern = pattern;
    this.required = required;
  }

  String name() {
    return name;
  }

  String label() {
    return label;
  }

  String pattern() {
    return pattern;
  }

  boolean required() {
    return required;
  }
}
