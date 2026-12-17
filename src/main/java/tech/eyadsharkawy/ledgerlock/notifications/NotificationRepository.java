package tech.eyadsharkawy.ledgerlock.notifications;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface NotificationRepository extends JpaRepository<NotificationEntity, UUID> {

  boolean existsByPaymentReferenceAndEventTypeAndChannel(
      String paymentReference, String eventType, NotificationChannel channel);

  List<NotificationEntity> findByStatusAndNextRetryAtLessThanEqualOrderByNextRetryAtAsc(
      NotificationStatus status, Instant now);

  List<NotificationEntity> findByPaymentReferenceOrderByCreatedAtAsc(String paymentReference);
}
