package tech.eyadsharkawy.ledgerlock.accounts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

class BootstrapAdminRunnerTest {

  @Test
  void propertiesAreUnconfiguredWhenAllCredentialsAreNullOrBlank() {
    BootstrapAdminProperties nullProps = new BootstrapAdminProperties(null, null, null, null);
    assertFalse(nullProps.isConfigured());

    BootstrapAdminProperties blankProps =
        new BootstrapAdminProperties("System Administrator", "   ", "", "  ");
    assertFalse(blankProps.isConfigured());
  }

  @Test
  void propertiesTrimValuesAndReportConfiguredWhenAllFieldsProvided() {
    BootstrapAdminProperties props =
        new BootstrapAdminProperties(
            "  Admin User  ",
            "  admin@ledgerlock.dev  ",
            "  +201000000001  ",
            "  StrongPass!2026  ");

    assertTrue(props.isConfigured());
    assertEquals("Admin User", props.fullName());
    assertEquals("admin@ledgerlock.dev", props.email());
    assertEquals("+201000000001", props.phoneNumber());
    assertEquals("StrongPass!2026", props.password());
  }

  @Test
  void propertiesRejectPartialConfiguration() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new BootstrapAdminProperties("Admin", "admin@example.com", "", ""));
    assertThrows(
        IllegalArgumentException.class,
        () -> new BootstrapAdminProperties("Admin", "", "+201000000001", "StrongPass!2026"));
    assertThrows(
        IllegalArgumentException.class,
        () -> new BootstrapAdminProperties("Admin", "admin@example.com", "+201000000001", "  "));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new BootstrapAdminProperties(
                "  ", "admin@example.com", "+201000000001", "StrongPass!"));
  }

  @Test
  void runnerSkipsBootstrapWhenUnconfigured() {
    AccountsService accountsService = mock(AccountsService.class);
    BootstrapAdminProperties properties =
        new BootstrapAdminProperties("System Administrator", "", "", "");
    BootstrapAdminRunner runner = new BootstrapAdminRunner(properties, accountsService);

    runner.run(null);

    verifyNoInteractions(accountsService);
  }

  @Test
  void runnerInvokesBootstrapAdminWhenConfigured() {
    AccountsService accountsService = mock(AccountsService.class);
    BootstrapAdminProperties properties =
        new BootstrapAdminProperties(
            "System Administrator", "admin@example.com", "+201000000001", "StrongPass!2026");
    when(accountsService.bootstrapAdmin(
            "System Administrator", "admin@example.com", "+201000000001", "StrongPass!2026"))
        .thenReturn(
            Optional.of(
                new AccountProfile(
                    UUID.randomUUID(),
                    AccountRole.ADMIN,
                    VerificationLevel.VERIFIED,
                    true,
                    false,
                    null)));
    BootstrapAdminRunner runner = new BootstrapAdminRunner(properties, accountsService);

    runner.run(null);

    verify(accountsService)
        .bootstrapAdmin(
            "System Administrator", "admin@example.com", "+201000000001", "StrongPass!2026");
  }
}
