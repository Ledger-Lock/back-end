package tech.eyadsharkawy.ledgerlock.accounts;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ledgerlock.bootstrap-admin")
record BootstrapAdminProperties(
    String fullName, String email, String phoneNumber, String password) {

  BootstrapAdminProperties {
    fullName = normalize(fullName);
    email = normalize(email);
    phoneNumber = normalize(phoneNumber);
    password = normalize(password);

    boolean anyCredentialSet = !email.isEmpty() || !phoneNumber.isEmpty() || !password.isEmpty();
    boolean anyFieldMissing =
        fullName.isEmpty() || email.isEmpty() || phoneNumber.isEmpty() || password.isEmpty();
    if (anyCredentialSet && anyFieldMissing) {
      throw new IllegalArgumentException(
          "ledgerlock.bootstrap-admin requires full-name, email, phone-number, and password"
              + " when any bootstrap credential is set");
    }
  }

  boolean isConfigured() {
    return !email.isEmpty();
  }

  private static String normalize(String value) {
    return value == null ? "" : value.trim();
  }
}
