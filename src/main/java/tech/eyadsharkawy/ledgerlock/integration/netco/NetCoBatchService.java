package tech.eyadsharkawy.ledgerlock.integration.netco;

import io.swagger.v3.oas.annotations.media.Schema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentStatus;
import tech.eyadsharkawy.ledgerlock.integration.BillerPaymentResultEvent;
import tech.eyadsharkawy.ledgerlock.integration.BillersProperties;
import tech.eyadsharkawy.ledgerlock.integration.http.BillerMoney;

/** Queues NetCo internet payments, generates daily CSV batch files, and reconciles result CSVs. */
@Service
public class NetCoBatchService {

  /** Metadata describing a generated NetCo batch CSV file. */
  @Schema(description = "Metadata describing a generated NetCo CSV batch file.")
  public record BatchFileInfo(
      @Schema(description = "Generated CSV file name", example = "netco-batch-20261217210000.csv")
          String fileName,
      @Schema(description = "Number of queued items written to the batch file", example = "12")
          int count,
      @Schema(description = "Filesystem path of the generated CSV file") String path) {}

  /** Summary counts returned after processing a NetCo settlement result CSV file. */
  @Schema(description = "Summary counts from ingesting a NetCo settlement result CSV.")
  public record ResultSummary(
      @Schema(description = "Items transitioned to PAID or FAILED", example = "10") int updated,
      @Schema(description = "Already-settled duplicate rows ignored", example = "1") int ignored,
      @Schema(description = "Rows whose payment reference was not found", example = "0")
          int unmatched,
      @Schema(description = "Malformed CSV rows skipped", example = "0") int invalid) {}

  /** Read-only view of a queued or settled NetCo batch item. */
  @Schema(description = "Read-only view of a NetCo batch payment item.")
  public record NetCoItemView(
      @Schema(description = "LedgerLock payment reference", example = "LL-20261217-0003")
          String reference,
      @Schema(description = "Customer internet account number", example = "12345678")
          String accountNumber,
      @Schema(description = "Payment amount in EGP", example = "200.00") BigDecimal amount,
      @Schema(description = "Current NetCo item lifecycle status") NetCoItemStatus status,
      @Schema(description = "Batch CSV file name once exported") String batchFile,
      @Schema(description = "Failure error code when status is FAILED") String errorCode) {

    static NetCoItemView of(NetCoBatchItemEntity item) {
      return new NetCoItemView(
          item.reference(),
          item.accountNumber(),
          item.amount(),
          item.status(),
          item.batchFile(),
          item.errorCode());
    }
  }

  private enum LineOutcome {
    UPDATED,
    IGNORED,
    UNMATCHED,
    INVALID
  }

  private static final Logger log = LoggerFactory.getLogger(NetCoBatchService.class);
  private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

  private final NetCoBatchItemRepository repository;
  private final BillersProperties properties;
  private final ApplicationEventPublisher publisher;
  private final Clock clock;

  NetCoBatchService(
      NetCoBatchItemRepository repository,
      BillersProperties properties,
      ApplicationEventPublisher publisher,
      Clock clock) {
    this.repository = repository;
    this.properties = properties;
    this.publisher = publisher;
    this.clock = clock;
  }

  /** Idempotently queues a NetCo payment reference for the next daily batch file. */
  @Transactional
  public NetCoItemView queue(String reference, String accountNumber, BigDecimal amount) {
    NetCoBatchItemEntity entity =
        repository
            .findByReference(reference)
            .orElseGet(
                () ->
                    repository.save(
                        new NetCoBatchItemEntity(reference, accountNumber, amount, clock)));
    return NetCoItemView.of(entity);
  }

  /** Finds a NetCo batch item by payment reference, or {@code null} if not present. */
  @Transactional(readOnly = true)
  public NetCoItemView find(String reference) {
    return repository.findByReference(reference).map(NetCoItemView::of).orElse(null);
  }

  /** Lists NetCo batch items, optionally filtered by {@link NetCoItemStatus}. */
  @Transactional(readOnly = true)
  public List<NetCoItemView> listViews(NetCoItemStatus status) {
    List<NetCoBatchItemEntity> items =
        status == null
            ? repository.findAllByOrderByCreatedAtAsc()
            : repository.findByStatusOrderByCreatedAtAsc(status);
    return items.stream().map(NetCoItemView::of).toList();
  }

  /** Writes all {@code QUEUED} payments to a CSV file in the configured outbox directory. */
  @Transactional
  public BatchFileInfo generateBatchFile() {
    List<NetCoBatchItemEntity> queued =
        repository.findByStatusOrderByCreatedAtAsc(NetCoItemStatus.QUEUED);
    if (queued.isEmpty()) {
      return new BatchFileInfo(null, 0, null);
    }

    StringBuilder csv = new StringBuilder("reference,account_number,amount\n");
    for (NetCoBatchItemEntity item : queued) {
      csv.append(Csv.escape(item.reference()))
          .append(',')
          .append(Csv.escape(item.accountNumber()))
          .append(',')
          .append(BillerMoney.plain(item.amount()))
          .append('\n');
    }
    String fileName = "netco_payments_" + LocalDateTime.now(clock).format(STAMP) + ".csv";
    try {
      Path dir = Path.of(properties.netco().outboxDir());
      Files.createDirectories(dir);
      Path file = dir.resolve(fileName);
      Files.writeString(file, csv);
      queued.forEach(item -> item.markSent(fileName, clock));
      log.info("NetCo batch {} written with {} payments", fileName, queued.size());
      return new BatchFileInfo(fileName, queued.size(), file.toString());
    } catch (IOException ex) {
      throw new UncheckedIOException("Cannot write NetCo batch file", ex);
    }
  }

  /** Parses a NetCo settlement result CSV and publishes events for newly finalized items. */
  @Transactional
  public ResultSummary processResultFile(String csv) {
    int updated = 0;
    int ignored = 0;
    int unmatched = 0;
    int invalid = 0;
    boolean firstRow = true;

    for (String raw : csv.split("\\R")) {
      String line = raw.trim();
      if (!line.isEmpty()) {
        List<String> columns = Csv.parseLine(line);
        boolean isHeaderRow = firstRow && "reference".equalsIgnoreCase(columns.getFirst());
        firstRow = false;
        if (!isHeaderRow) {
          switch (processColumns(columns)) {
            case UPDATED -> updated++;
            case IGNORED -> ignored++;
            case UNMATCHED -> unmatched++;
            default -> invalid++;
          }
        }
      }
    }
    return new ResultSummary(updated, ignored, unmatched, invalid);
  }

  private LineOutcome processColumns(List<String> columns) {
    if (columns.size() < 2) {
      return LineOutcome.INVALID;
    }
    String reference = columns.get(0);
    String status = columns.get(1).toUpperCase();
    String error = columns.size() > 2 && !columns.get(2).isBlank() ? columns.get(2) : null;

    Optional<NetCoBatchItemEntity> maybeItem = repository.findByReference(reference);
    if (maybeItem.isEmpty()) {
      log.warn("NetCo result for unknown reference {}", reference);
      return LineOutcome.UNMATCHED;
    }
    NetCoBatchItemEntity item = maybeItem.get();
    if (item.status() != NetCoItemStatus.SENT) {
      return LineOutcome.IGNORED;
    }
    if ("PAID".equals(status)) {
      item.markPaid(clock);
      publish(reference, BillerPaymentStatus.CONFIRMED, null, null);
      return LineOutcome.UPDATED;
    }
    if ("FAILED".equals(status)) {
      item.markFailed(error, clock);
      publish(reference, BillerPaymentStatus.REFUSED, error, "NetCo refused the payment");
      return LineOutcome.UPDATED;
    }
    return LineOutcome.INVALID;
  }

  private void publish(
      String reference, BillerPaymentStatus status, String errorCode, String message) {
    publisher.publishEvent(
        new BillerPaymentResultEvent(
            reference, NetCoAdapter.CODE, status, null, errorCode, message, "RESULT_FILE"));
  }
}
