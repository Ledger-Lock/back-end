package tech.eyadsharkawy.ledgerlock.reconciliation;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import tech.eyadsharkawy.ledgerlock.accounts.AccountRole;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
import tech.eyadsharkawy.ledgerlock.fees.ServiceCategory;
import tech.eyadsharkawy.ledgerlock.payment.PaymentExecutionResult;
import tech.eyadsharkawy.ledgerlock.payment.PaymentExecutionService;
import tech.eyadsharkawy.ledgerlock.payment.PaymentRequest;
import tech.eyadsharkawy.ledgerlock.testsupport.TestAuth;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReconciliationApiTests {

  @Autowired private MockMvc mvc;
  @Autowired private TestAuth auth;
  @Autowired private AccountsService accountsService;
  @Autowired private PaymentExecutionService paymentExecutionService;
  @Autowired private JdbcTemplate jdbcTemplate;

  @AfterEach
  void clearAuth() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void reconcilesSettlementCsvPersistsJsonbReportAndWritesAuditLog() throws Exception {
    UUID customerId = UUID.randomUUID();
    authenticate(customerId, "ROLE_CUSTOMER");
    accountsService.registerAccount(customerId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    accountsService.creditTopUp(customerId, new BigDecimal("500.00"), "TOPUP-REC-1", "Deposit");

    String completedRef = "LL-REC-OK-" + UUID.randomUUID();
    PaymentExecutionResult completed =
        paymentExecutionService.startPayment(
            new PaymentRequest(
                completedRef,
                "idem-" + completedRef,
                customerId,
                customerId,
                "ELECTROCO",
                ServiceCategory.ELECTRICITY,
                new BigDecimal("100.00"),
                "12345678"));
    paymentExecutionService.markSentToBiller(completed.payment().id());
    paymentExecutionService.complete(completed.payment().id(), "Confirmed");

    String failedRef = "LL-REC-FAIL-" + UUID.randomUUID();
    PaymentExecutionResult failed =
        paymentExecutionService.startPayment(
            new PaymentRequest(
                failedRef,
                "idem-" + failedRef,
                customerId,
                customerId,
                "ELECTROCO",
                ServiceCategory.ELECTRICITY,
                new BigDecimal("60.00"),
                "12345678"));
    paymentExecutionService.markSentToBiller(failed.payment().id());
    paymentExecutionService.fail(failed.payment().id(), "Refused");

    UUID supportId = UUID.randomUUID();
    authenticate(supportId, "ROLE_CUSTOMER");
    accountsService.registerAccount(supportId, AccountRole.SUPPORT, VerificationLevel.VERIFIED);
    authenticate(supportId, "ROLE_SUPPORT");

    String today = LocalDate.now(ZoneId.of("Africa/Cairo")).toString();
    String csv =
        """
        reference,amount,status,billerTransactionId
        %s,100.00,SETTLED,ELC-100
        %s,60.00,SETTLED,ELC-101
        """
            .formatted(completedRef, failedRef);

    String supportBearer = auth.bearer(supportId, "SUPPORT");
    mvc.perform(
            post("/api/v1/reconciliation/reports")
                .header("Authorization", supportBearer)
                .param("billerCode", "ELECTROCO")
                .param("settlementDate", today)
                .contentType("text/csv")
                .content(csv))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.matchedCount").value(1))
        .andExpect(jsonPath("$.discrepancyCount").value(1))
        .andExpect(jsonPath("$.discrepancies", hasSize(1)))
        .andExpect(jsonPath("$.discrepancies[0].type").value("STATUS_MISMATCH"));

    mvc.perform(
            get("/api/v1/reconciliation/reports")
                .header("Authorization", supportBearer)
                .param("billerCode", "ELECTROCO"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)));

    Long auditCount =
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs where actor_id = ? and action = 'RECONCILIATION_COMPLETED'",
            Long.class,
            supportId);
    assertEquals(1L, auditCount);
  }

  private static void authenticate(UUID actorId, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                actorId.toString(), "test", List.of(() -> role)));
  }
}
