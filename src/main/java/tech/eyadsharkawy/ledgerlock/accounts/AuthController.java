package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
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
@Tag(
    name = "Authentication",
    description = "Register new customer accounts and obtain stateless JWT bearer tokens.")
class AuthController {

  private static final String MEDIA_JSON = "application/json";

  private final AccountsService accountsService;
  private final JwtTokenService jwtTokenService;

  AuthController(AccountsService accountsService, JwtTokenService jwtTokenService) {
    this.accountsService = accountsService;
    this.jwtTokenService = jwtTokenService;
  }

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  @SecurityRequirements
  @Operation(
      summary = "Register customer account",
      description =
          "Self-registers a new CUSTOMER account at BASIC verification level and initializes an"
              + " empty EGP wallet.")
  @ApiResponse(responseCode = "201", description = "Customer account registered")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid registration payload or validation error",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Invalid request\"}")))
  @ApiResponse(
      responseCode = "409",
      description = "Email or phone number already registered",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema =
                  @Schema(type = "object", example = "{\"error\":\"Email already registered\"}")))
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
  @SecurityRequirements
  @Operation(
      summary = "Authenticate and issue JWT",
      description =
          "Validates email and password for an active account and returns a stateless HS256 JWT"
              + " bearer token.")
  @ApiResponse(responseCode = "200", description = "Authentication succeeded")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid login payload or validation error",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Invalid request\"}")))
  @ApiResponse(
      responseCode = "401",
      description = "Invalid credentials or inactive account",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Invalid credentials\"}")))
  LoginResponse login(@Valid @RequestBody LoginRequest request) {
    AccountProfile profile = accountsService.authenticate(request.email(), request.password());
    JwtTokenService.IssuedToken token =
        jwtTokenService.issueToken(profile.id(), profile.role().name());
    return new LoginResponse(token.accessToken(), "Bearer", token.expiresIn());
  }

  @Schema(description = "Request payload to self-register a new customer account.")
  record RegisterCustomerRequest(
      @Schema(description = "Customer full name", example = "Eyad Sharkawy")
          @NotBlank @Size(max = 255) String fullName,
      @Schema(description = "Unique customer email address", example = "eyad@example.com")
          @NotBlank @Email @Size(max = 255) String email,
      @Schema(description = "Unique customer phone number", example = "+201001234567")
          @NotBlank @Size(max = 32) String phoneNumber,
      @Schema(description = "Account password", example = "StrongPass!2026") @NotBlank String password) {}

  @Schema(description = "Email and password credentials for authentication.")
  record LoginRequest(
      @Schema(description = "Registered email address", example = "eyad@example.com")
          @NotBlank @Email @Size(max = 255) String email,
      @Schema(description = "Account password", example = "StrongPass!2026") @NotBlank String password) {}

  @Schema(description = "Stateless JWT bearer token response.")
  record LoginResponse(
      @Schema(description = "Signed HS256 JWT access token") String accessToken,
      @Schema(description = "Token scheme", example = "Bearer") String tokenType,
      @Schema(description = "Token lifetime in seconds", example = "3600") long expiresIn) {}

  @Schema(description = "Registered customer profile summary.")
  record RegisterCustomerResponse(
      @Schema(description = "Newly created account UUID") UUID id,
      @Schema(description = "Customer full name", example = "Eyad Sharkawy") String fullName,
      @Schema(description = "Normalized email address", example = "eyad@example.com") String email,
      @Schema(description = "Normalized phone number", example = "+201001234567")
          String phoneNumber,
      @Schema(description = "Assigned account role", example = "CUSTOMER") AccountRole role,
      @Schema(description = "Initial verification tier", example = "BASIC")
          VerificationLevel verificationLevel) {}
}
