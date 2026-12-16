package tech.eyadsharkawy.ledgerlock.payment;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface PaymentIntentRepository extends JpaRepository<PaymentIntentEntity, UUID> {

  Optional<PaymentIntentEntity> findByPaymentId(UUID paymentId);
}
