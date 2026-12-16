package tech.eyadsharkawy.ledgerlock.catalog;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "billers")
class BillerEntity {

  @Id private UUID id;

  @Column(nullable = false, unique = true, length = 30)
  private String code;

  @Column(nullable = false, length = 100)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private BillerProtocol protocol;

  @Column(nullable = false)
  private boolean active = true;

  @OneToMany(mappedBy = "biller", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("serviceCode ASC")
  private List<BillerServiceEntity> services = new ArrayList<>();

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected BillerEntity() {}

  BillerEntity(String code, String name, BillerProtocol protocol, Clock clock) {
    this.id = UUID.randomUUID();
    this.code = code;
    this.name = name;
    this.protocol = protocol;
    Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    this.createdAt = now;
    this.updatedAt = now;
  }

  void touch(Clock clock) {
    this.updatedAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
  }

  UUID id() {
    return id;
  }

  String code() {
    return code;
  }

  String name() {
    return name;
  }

  void setName(String name) {
    this.name = name;
  }

  BillerProtocol protocol() {
    return protocol;
  }

  void setProtocol(BillerProtocol protocol) {
    this.protocol = protocol;
  }

  boolean active() {
    return active;
  }

  void setActive(boolean active) {
    this.active = active;
  }

  List<BillerServiceEntity> services() {
    return services;
  }
}
