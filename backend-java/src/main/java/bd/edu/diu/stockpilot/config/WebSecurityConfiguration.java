package bd.edu.diu.stockpilot.config;

import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.repository.UserRepository;
import bd.edu.diu.stockpilot.security.*;
import java.net.URI;
import java.time.Clock;
import java.util.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.*;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.*;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.session.*;
import org.springframework.security.web.context.*;
import org.springframework.security.web.csrf.*;
import org.springframework.web.cors.*;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class WebSecurityConfiguration {
  @Bean
  public ErrorResponder errorResponder(JsonMapper json) {
    return new ErrorResponder(json);
  }

  @Bean
  public AuthThrottle authThrottle(Clock clock) {
    return new AuthThrottle(clock);
  }

  @Bean
  public AuthenticationManager authenticationManager(
      JdbcAccountDetailsService details, PasswordEncoder passwords) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider(details);
    provider.setPasswordEncoder(passwords);
    return new ProviderManager(provider);
  }

  @Bean
  public CsrfTokenRepository csrfTokens() {
    return new HttpSessionCsrfTokenRepository();
  }

  @Bean
  public SecurityContextRepository securityContexts() {
    return new HttpSessionSecurityContextRepository();
  }

  @Bean
  public SessionEnder sessionEnder(CsrfTokenRepository csrf) {
    return new SessionEnder(csrf);
  }

  @Bean
  public SessionAuthenticationStrategy sessionAuthenticationStrategy(CsrfTokenRepository csrf) {
    return new CompositeSessionAuthenticationStrategy(
        List.of(new ChangeSessionIdAuthenticationStrategy(), new CsrfAuthenticationStrategy(csrf)));
  }

  @Bean
  public SessionAuthenticationService sessionAuthentication(
      AuthenticationManager manager,
      SessionAuthenticationStrategy strategy,
      SecurityContextRepository contexts,
      AccountService accounts,
      Environment environment) {
    int seconds =
        Math.toIntExact(
            org.springframework.boot.convert.DurationStyle.detectAndParse(
                    environment.getProperty("server.servlet.session.timeout", "30m"))
                .getSeconds());
    return new SessionAuthenticationService(manager, strategy, contexts, accounts, seconds);
  }

  private Set<String> allowedOrigins(Environment environment) {
    Set<String> result = new HashSet<>();
    for (String entry :
        environment.getProperty("stockpilot.security.allowed-origins", "").split(",")) {
      String origin = entry.strip();
      if (origin.isEmpty()) {
        continue;
      }
      URI uri = URI.create(origin);
      if (origin.contains("*")
          || uri.getHost() == null
          || (!"http".equals(uri.getScheme()) && !"https".equals(uri.getScheme()))
          || uri.getUserInfo() != null
          || uri.getQuery() != null
          || uri.getFragment() != null
          || !uri.getPath().isEmpty()) {
        throw new IllegalStateException("CORS origins must be exact HTTP(S) origins");
      }
      result.add(origin);
    }
    return result;
  }

  @Bean
  public FilterRegistrationBean<RequestBoundaryFilter> boundaryFilter(
      Environment environment, ErrorResponder errors) {
    FilterRegistrationBean<RequestBoundaryFilter> registration = new FilterRegistrationBean<>();
    registration.setFilter(
        new RequestBoundaryFilter(
            allowedOrigins(environment), errors, !environment.matchesProfiles("dev", "test")));
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
    return registration;
  }

  @Bean
  public SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      UserRepository repository,
      SessionEnder sessions,
      ErrorResponder errors,
      CsrfTokenRepository csrf,
      SecurityContextRepository contexts,
      Environment environment)
      throws Exception {
    boolean insecure =
        !environment.getProperty("server.servlet.session.cookie.secure", Boolean.class, true);
    boolean local = environment.matchesProfiles("dev", "test");
    if (insecure
        && (!local
            || !Set.of("127.0.0.1", "::1", "localhost")
                .contains(environment.getProperty("server.address", "")))) {
      throw new IllegalStateException(
          "Insecure cookies are permitted only in explicit loopback dev/test profiles");
    }
    CorsConfiguration cors = new CorsConfiguration();
    cors.setAllowedOrigins(new ArrayList<>(allowedOrigins(environment)));
    cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    cors.setAllowedHeaders(
        List.of("Content-Type", "X-CSRF-TOKEN", "Idempotency-Key", "If-Match", "Accept"));
    cors.setExposedHeaders(List.of("X-Correlation-ID", "Location"));
    cors.setAllowCredentials(true);
    cors.setMaxAge(600L);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", cors);
    http.cors(config -> config.configurationSource(source))
        .csrf(config -> config.csrfTokenRepository(csrf))
        .securityContext(config -> config.securityContextRepository(contexts))
        .sessionManagement(
            config -> config.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
        .formLogin(config -> config.disable())
        .httpBasic(config -> config.disable())
        .requestCache(config -> config.disable())
        .authorizeHttpRequests(
            config ->
                config
                    .requestMatchers(
                        HttpMethod.GET,
                        "/api/v1/health",
                        "/api/v1/auth/csrf",
                        "/api/v1/auth/password-policy",
                        "/api/v1/demo/status")
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login")
                    .permitAll()
                    .requestMatchers("/api/v1/users", "/api/v1/users/**")
                    .hasAnyRole("SYSTEM_ADMIN","MARKET_ADMIN")
                    .requestMatchers("/api/v1/me", "/api/v1/auth/me", "/api/v1/auth/password")
                    .authenticated()
                    .requestMatchers(
                        "/api/v1/products",
                        "/api/v1/products/**",
                        "/api/v1/product-categories",
                        "/api/v1/product-categories/**",
                        "/api/v1/warehouses",
                        "/api/v1/warehouses/**",
                        "/api/v1/storage-units",
                        "/api/v1/storage-units/**")
                    .authenticated()
                    .requestMatchers(
                        "/api/v1/storage-requests",
                        "/api/v1/storage-requests/**",
                        "/api/v1/deposits",
                        "/api/v1/deposits/**",
                        "/api/v1/batches",
                        "/api/v1/batches/**",
                        "/api/v1/stock-movements",
                        "/api/v1/stock-movements/**",
                        "/api/v1/inventory/summary")
                    .authenticated()
                    .requestMatchers(
                        "/api/v1/billing-runs",
                        "/api/v1/billing-preview",
                        "/api/v1/invoices",
                        "/api/v1/invoices/**",
                        "/api/v1/financial-summary",
                        "/api/v1/notifications",
                        "/api/v1/notifications/**")
                    .authenticated()
                    .requestMatchers(
                        "/api/v1/withdrawals",
                        "/api/v1/withdrawals/**",
                        "/api/v1/releases",
                        "/api/v1/releases/**",
                        "/api/v1/sale-intents",
                        "/api/v1/sale-intents/**",
                        "/api/v1/sales",
                        "/api/v1/sales/**",
                        "/api/v1/sales-summary")
                    .authenticated()
                    .requestMatchers(
                        "/api/v1/markets",
                        "/api/v1/markets/**",
                        "/api/v1/market-prices",
                        "/api/v1/market-prices/**",
                        "/api/v1/market-analysis",
                        "/api/v1/forecasts",
                        "/api/v1/forecasts/**",
                        "/api/v1/forecast-evaluations")
                    .authenticated()
                    .requestMatchers("/api/v1/ai/availability", "/api/v1/recommendations/**")
                    .authenticated()
                    .requestMatchers("/api/v1/workspace/lookup", "/api/v1/v3/**")
                    .authenticated()
                    .requestMatchers("/api/v1/me/ai-settings", "/api/v1/me/ai-settings/**")
                    .authenticated()
                    .requestMatchers(
                        HttpMethod.GET, "/api/v1/v4/accounts", "/api/v1/v4/market-prices", "/api/v1/v4/market-comparisons")
                    .authenticated()
                    .requestMatchers(
                        HttpMethod.POST, "/api/v1/v4/cost-preview", "/api/v1/v4/registration-cost-preview", "/api/v1/v4/sale-review")
                    .authenticated()
                    .requestMatchers("/api/v1/v5/**", "/api/v1/v10/bookings", "/api/v1/v10/bookings/**", "/api/v1/v10/product-overview/**")
                    .authenticated()
                    .requestMatchers("/api/v1/v12/chats", "/api/v1/v12/chats/**")
                    .hasAnyRole("FARMER","TRADER","WAREHOUSE_MANAGER")
                    .anyRequest()
                    .denyAll())
        .exceptionHandling(
            config ->
                config
                    .authenticationEntryPoint(
                        (request, response, error) ->
                            errors.write(
                                request,
                                response,
                                401,
                                "AUTHENTICATION_REQUIRED",
                                "Authentication required"))
                    .accessDeniedHandler(
                        (request, response, error) ->
                            errors.write(
                                request,
                                response,
                                403,
                                error instanceof CsrfException ? "CSRF_REJECTED" : "ACCESS_DENIED",
                                error instanceof CsrfException
                                    ? "A valid CSRF token is required"
                                    : "Access denied")))
        .logout(
            config ->
                config
                    .logoutUrl("/api/v1/auth/logout")
                    .invalidateHttpSession(true)
                    .clearAuthentication(true)
                    .deleteCookies("STOCKPILOT_SESSION")
                    .logoutSuccessHandler((request, response, auth) -> response.setStatus(204)))
        .addFilterAfter(
            new ActiveAccountFilter(repository, sessions, errors),
            AnonymousAuthenticationFilter.class);
    return http.build();
  }
}
