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
import tech.eyadsharkawy.ledgerlock.security.JwtTokenService;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
class AuthController {

  private final AccountsService accountsService;
  private final JwtTokenService jwtTokenService;

  AuthController(AccountsService accountsService, JwtTokenService jwtTokenService) {
    this.accountsService = accountsService;
    this.jwtTokenService = jwtTokenService;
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

  @PostMapping("/login")
  LoginResponse login(@Valid @RequestBody LoginRequest request) {
    AccountProfile profile = accountsService.authenticate(request.email(), request.password());
    JwtTokenService.IssuedToken token =
        jwtTokenService.issueToken(profile.id(), profile.role().name());
    return new LoginResponse(token.accessToken(), "Bearer", token.expiresIn());
  }

  record RegisterCustomerRequest(
      @NotBlank @Size(max = 255) String fullName,
      @NotBlank @Email @Size(max = 255) String email,
      @NotBlank @Size(max = 32) String phoneNumber,
      @NotBlank String password) {}

  record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}
  record LoginRequest(@NotBlank @Email @Size(max = 255) String email, @NotBlank String password) {}

  record LoginResponse(String accessToken, String tokenType, long expiresIn) {}

  record RegisterCustomerResponse(
      UUID id,
      String fullName,
      String email,
      String phoneNumber,
      AccountRole role,
      VerificationLevel verificationLevel) {}
}
