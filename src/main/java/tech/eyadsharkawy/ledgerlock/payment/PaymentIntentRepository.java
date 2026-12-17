package tech.eyadsharkawy.ledgerlock.payment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface PaymentIntentRepository extends JpaRepository<PaymentIntentEntity, UUID> {

  Optional<PaymentIntentEntity> findByPaymentId(UUID paymentId);

  List<PaymentIntentEntity> findByPaymentIdIn(Collection<UUID> paymentIds);
}
