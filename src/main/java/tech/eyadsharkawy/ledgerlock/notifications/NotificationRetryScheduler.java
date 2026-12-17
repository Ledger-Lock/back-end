package tech.eyadsharkawy.ledgerlock.notifications;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Periodically retries pending notifications whose backoff interval has elapsed. */
@Component
@ConditionalOnProperty(
    name = "ledgerlock.notifications.retry-scheduler-enabled",
    havingValue = "true",
    matchIfMissing = true)
public class NotificationRetryScheduler {

  private final NotificationRepository repository;
  private final NotificationService notificationService;
  private final Clock clock;

  NotificationRetryScheduler(
      NotificationRepository repository, NotificationService notificationService, Clock clock) {
    this.repository = repository;
    this.notificationService = notificationService;
    this.clock = clock;
  }

  /** Processes all due PENDING notifications and returns the count attempted. */
  @Scheduled(fixedDelayString = "${ledgerlock.notifications.retry-poll-interval:30s}")
  public int retryDueNotifications() {
    List<NotificationEntity> due =
        repository.findByStatusAndNextRetryAtLessThanEqualOrderByNextRetryAtAsc(
            NotificationStatus.PENDING, Instant.now(clock));
    for (NotificationEntity entity : due) {
      notificationService.dispatchNotification(entity.id());
    }
    return due.size();
  }
}
