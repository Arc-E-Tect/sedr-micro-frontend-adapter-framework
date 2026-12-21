package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.ProblemDetailWriter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.GatewayScopes;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.GatewayTrustFilter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.SessionLifetimeFilter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login.OidcLogin;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.logout.OidcLogout;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthenticatedAuthorizationManager;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRepository;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Spring Security configuration for the MFA.
 *
 * <p>With sessions on, Spring Security reads the user from the session that the login
 * started ({@link com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.UserSession}).
 * Nothing else in the chain starts one; with sessions off it is stateless.
 *
 * <p>Authorization rules:
 * <ul>
 *   <li>Error dispatches (to {@code /error}) are always permitted, so an error
 *       reaches the caller with its own status instead of {@code 401}.</li>
 *   <li>{@code /actuator/health} and {@code /actuator/info} are always public.</li>
 *   <li>{@code /auth/**} (login, callback, logout, session) is public when login is on
 *       ({@code mfe-adapter.security.login.enabled=true}): it is how a user gets a
 *       session. With login off it is an ordinary path to the microservice.</li>
 *   <li>Every other request requires a valid MFA session when sessions are on
 *       ({@code mfe-adapter.security.session.enabled=true}), and is public otherwise.</li>
 *   <li>With gateway trust on ({@code mfe-adapter.security.gateway-trust.enabled=true}),
 *       every other request also needs an API-key scope that allows its method:
 *       only {@code WRITE} allows more than GET, HEAD and OPTIONS.</li>
 * </ul>
 * A request that needs a session and has none gets {@code 401 Unauthorized}
 * with RFC 9457 problem details ({@code application/problem+json}); one whose
 * scope doesn't allow its method gets {@code 403 Forbidden} in the same format.
 *
 * <p>With sessions on, the chain also protects against cross-site request forgery (CSRF):
 * every method but GET, HEAD, OPTIONS and TRACE needs the token from the
 * {@link CsrfTokenRepository}, repeated in a header, on every path, so for the logout too.
 * A request without it gets {@code 403 Forbidden}, before its session and scope are checked.
 * With sessions off there is no cookie that another site could abuse, and no token.
 *
 * <p>Imported by {@link MfeAdapterAutoConfiguration}.
 * The chain steps aside when the application defines its own
 * {@link SecurityFilterChain}.
 * It has a {@link GatewayTrustFilter} only with gateway trust on, a
 * {@link SessionLifetimeFilter} only with sessions on, and the {@link OidcLogin} and
 * {@link OidcLogout} only with login on.
 */
@EnableWebSecurity
public class SecurityConfiguration {

    private final ObjectProvider<GatewayTrustFilter> gatewayTrustFilter;
    private final ObjectProvider<OidcLogin> oidcLogin;
    private final ObjectProvider<OidcLogout> oidcLogout;
    private final ObjectProvider<CsrfTokenRepository> csrfTokenRepository;
    private final MfeAdapterProperties mfeAdapterProperties;

    public SecurityConfiguration(ObjectProvider<GatewayTrustFilter> gatewayTrustFilter,
                                 ObjectProvider<OidcLogin> oidcLogin,
                                 ObjectProvider<OidcLogout> oidcLogout,
                                 ObjectProvider<CsrfTokenRepository> csrfTokenRepository,
                                 MfeAdapterProperties mfeAdapterProperties) {
        this.gatewayTrustFilter = gatewayTrustFilter;
        this.oidcLogin = oidcLogin;
        this.oidcLogout = oidcLogout;
        this.csrfTokenRepository = csrfTokenRepository;
        this.mfeAdapterProperties = mfeAdapterProperties;
    }

    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain.class)
    public SecurityFilterChain mfeAdapterSecurityFilterChain(HttpSecurity http) throws Exception {
        MfeAdapterProperties.Security security = mfeAdapterProperties.getSecurity();
        boolean sessionEnabled = security.getSession().isEnabled();
        boolean loginEnabled = security.getLogin().isEnabled();
        GatewayTrustFilter gatewayTrust = gatewayTrustFilter.getIfAvailable();

        http
                // Only the login starts a session; with sessions off there is none to read either.
                .sessionManagement(session -> session.sessionCreationPolicy(
                        sessionEnabled ? SessionCreationPolicy.NEVER : SessionCreationPolicy.STATELESS))

                // A rejected request gets 401 and is not replayed after the login.
                .requestCache(cache -> cache.disable())

                // Only a request with a session cookie can be forged by another site
                .csrf(csrf -> {
                    if (sessionEnabled) {
                        csrf.spa().csrfTokenRepository(csrfTokenRepository.getObject());
                    } else {
                        csrf.disable();
                    }
                })

                // Authorisation rules
                .authorizeHttpRequests(auth -> {
                    auth
                            // Error dispatches report the original failure; securing them turns every error into 401
                            .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                            // Health and info endpoints are always public
                            .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll();
                    if (loginEnabled) {
                        // Login, callback and logout are how a user gets and ends a session
                        auth.requestMatchers("/auth/**").permitAll();
                    }
                    // Everything else requires a valid MFA session and a scope that allows the method,
                    // each only when its capability is on
                    List<AuthorizationManager<RequestAuthorizationContext>> rules = new ArrayList<>();
                    if (sessionEnabled) {
                        rules.add(AuthenticatedAuthorizationManager.authenticated());
                    }
                    if (gatewayTrust != null) {
                        rules.add(GatewayScopes.allowsMethod());
                    }
                    auth.anyRequest().access(allOf(rules));
                })

                // Problem details instead of Spring Security's bodiless 403.
                // A request without a user is denied through the entry point: with sessions on
                // it lacks a session, with sessions off only its scope can be the reason.
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, e) -> {
                            if (sessionEnabled) {
                                ProblemDetailWriter.write(request, response,
                                        HttpStatus.UNAUTHORIZED, "A valid session is required");
                            } else {
                                writeScopeDenied(request, response);
                            }
                        })
                        .accessDeniedHandler((request, response, e) -> {
                            if (e instanceof CsrfException) {
                                ProblemDetailWriter.write(request, response,
                                        HttpStatus.FORBIDDEN, "A valid CSRF token is required");
                            } else {
                                writeScopeDenied(request, response);
                            }
                        }));

        // Gateway trust: reject requests that don't come through the API Gateway
        if (gatewayTrust != null) {
            http.addFilterBefore(gatewayTrust, UsernamePasswordAuthenticationFilter.class);
        }

        // Sessions: end one at its maximum lifetime, before Spring Security reads the user from it
        if (sessionEnabled) {
            http.addFilterBefore(
                    new SessionLifetimeFilter(mfeAdapterProperties.getSession().getMaxLifetime()),
                    SecurityContextHolderFilter.class);
        }

        // Login: /auth/login and /auth/callback are answered by the chain itself
        oidcLogin.ifAvailable(login -> login.applyTo(http));

        // Logout: /auth/logout, and the identity provider's back-channel logout when it is on
        oidcLogout.ifAvailable(logout -> logout.applyTo(http));

        return http.build();
    }

    // No rules: every request is granted
    @SuppressWarnings("unchecked")
    private static AuthorizationManager<RequestAuthorizationContext> allOf(
            List<AuthorizationManager<RequestAuthorizationContext>> rules) {
        return AuthorizationManagers.allOf(new AuthorizationDecision(true),
                rules.toArray(AuthorizationManager[]::new));
    }

    private static void writeScopeDenied(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        ProblemDetailWriter.write(request, response, HttpStatus.FORBIDDEN,
                "The API key's scope does not allow this request");
    }
}
