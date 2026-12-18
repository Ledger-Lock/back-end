package tech.eyadsharkawy.ledgerlock.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/** Security bean configuration for password hashing and stateless HS256 JWT authentication. */
@Configuration
@EnableConfigurationProperties({JwtProperties.class, CorsProperties.class})
class SecurityConfiguration {

  private static final String ROLE_ADMIN = "ADMIN";

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  SecretKey jwtSigningKey(JwtProperties properties) {
    return new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
  }

  @Bean
  JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
    return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSigningKey));
  }

  @Bean
  JwtDecoder jwtDecoder(SecretKey jwtSigningKey) {
    return NimbusJwtDecoder.withSecretKey(jwtSigningKey).macAlgorithm(MacAlgorithm.HS256).build();
  }

  // Stateless Bearer-JWT API (SessionCreationPolicy.STATELESS, no session cookies): CSRF is N/A.
  @SuppressWarnings("java:S4502")
  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      JwtDecoder jwtDecoder,
      ObjectProvider<DevActorHeaderFilter> devActorHeaderFilter) {
    AuthenticationEntryPoint unauthorizedEntryPoint =
        (request, response, authException) -> {
          response.setStatus(HttpStatus.UNAUTHORIZED.value());
          response.setContentType(MediaType.APPLICATION_JSON_VALUE);
          response.getWriter().write("{\"error\":\"Unauthorized\"}");
        };

    http.cors(Customizer.withDefaults())
        .csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers(
                        HttpMethod.POST,
                        "/api/v1/auth/register",
                        "/api/v1/auth/login",
                        "/api/v1/callbacks/topupnet")
                    .permitAll()
                    .requestMatchers(
                        "/actuator/health",
                        "/v3/api-docs/**",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/",
                        "/mock/**")
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/admin/accounts")
                    .hasRole(ROLE_ADMIN)
                    .requestMatchers(
                        "/api/v1/admin/accounts/*/block", "/api/v1/admin/accounts/*/unblock")
                    .hasRole("SUPPORT")
                    .requestMatchers("/api/v1/admin/accounts/**")
                    .hasAnyRole("SUPPORT", ROLE_ADMIN)
                    .requestMatchers("/api/v1/admin/**")
                    .hasRole(ROLE_ADMIN)
                    .anyRequest()
                    .authenticated())
        .oauth2ResourceServer(
            oauth2 ->
                oauth2
                    .authenticationEntryPoint(unauthorizedEntryPoint)
                    .jwt(
                        jwt ->
                            jwt.decoder(jwtDecoder)
                                .jwtAuthenticationConverter(SecurityConfiguration::convertJwt)))
        .exceptionHandling(
            exceptions ->
                exceptions
                    .authenticationEntryPoint(unauthorizedEntryPoint)
                    .accessDeniedHandler(
                        (request, response, accessDeniedException) -> {
                          response.setStatus(HttpStatus.FORBIDDEN.value());
                          response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                          response.getWriter().write("{\"error\":\"Forbidden\"}");
                        }));

    DevActorHeaderFilter devFilter = devActorHeaderFilter.getIfAvailable();
    if (devFilter != null) {
      http.addFilterAfter(devFilter, BearerTokenAuthenticationFilter.class);
    }
    return http.build();
  }

  @Bean
  @ConditionalOnBean(DevActorHeaderFilter.class)
  FilterRegistrationBean<DevActorHeaderFilter> disableDevActorServletRegistration(
      DevActorHeaderFilter filter) {
    FilterRegistrationBean<DevActorHeaderFilter> registration =
        new FilterRegistrationBean<>(filter);
    registration.setEnabled(false);
    return registration;
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
    CorsConfiguration configuration = new CorsConfiguration();
    configuration.setAllowedOrigins(properties.allowedOrigins());
    configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
    configuration.setAllowCredentials(false);
    configuration.setMaxAge(3600L);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", configuration);
    return source;
  }

  private static AbstractAuthenticationToken convertJwt(Jwt jwt) {
    String subject = jwt.getSubject();
    if (subject == null || subject.isBlank()) {
      throw new BadCredentialsException("JWT subject claim is required");
    }
    String role = jwt.getClaimAsString("role");
    List<SimpleGrantedAuthority> authorities =
        role == null || role.isBlank()
            ? List.of()
            : List.of(new SimpleGrantedAuthority("ROLE_" + role));
    return new UsernamePasswordAuthenticationToken(subject, jwt, authorities);
  }
}
