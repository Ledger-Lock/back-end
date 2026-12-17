package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
class AuthController {

  private final AccountsService accountsService;

  AuthController(AccountsService accountsService) {
    this.accountsService = accountsService;
  }

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  RegisterCustomerResponse register(@Valid @RequestBody RegisterCustomerRequest request) {
    AccountProfile profile =
        accountsService.registerCustomer(
            request.fullName(), request.email(), request.phoneNumber(), request.password());
    return new RegisterCustomerResponse(
        profile.id(),
        request.fullName().trim(),
        request.email().trim().toLowerCase(Locale.ROOT),
        request.phoneNumber().trim(),
        profile.role(),
        profile.verificationLevel());
  }

  record RegisterCustomerRequest(
      @NotBlank @Size(max = 255) String fullName,
      @NotBlank @Email @Size(max = 255) String email,
      @NotBlank @Size(max = 32) String phoneNumber,
      @NotBlank String password) {}

  record RegisterCustomerResponse(
      UUID id,
      String fullName,
      String email,
      String phoneNumber,
      AccountRole role,
      VerificationLevel verificationLevel) {}
}
