package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.SessionStorePort;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.ProblemDetailWriter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.GatewayScopes;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.GatewayTrustFilter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.SessionAuthenticationFilter;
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

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Spring Security configuration for the MFA.
 *
 * <p>The MFA manages its own session cookie; the underlying HTTP session
 * is therefore stateless from Spring Security's perspective.
 * The {@link SessionAuthenticationFilter} turns a valid MFA session into an
 * {@link org.springframework.security.core.Authentication}.
 *
 * <p>Authorization rules:
 * <ul>
 *   <li>Error dispatches (to {@code /error}) are always permitted, so an error
 *       reaches the caller with its own status instead of {@code 401}.</li>
 *   <li>{@code /actuator/health} and {@code /actuator/info} are always public.</li>
 *   <li>{@code /auth/**} (login, callback, logout) is public when login is on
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
 * <p>Imported by {@link MfeAdapterAutoConfiguration}.
 * The chain steps aside when the application defines its own
 * {@link SecurityFilterChain}.
 * It has a {@link GatewayTrustFilter} only with gateway trust on, and a
 * {@link SessionAuthenticationFilter} only with sessions on.
 */
@EnableWebSecurity
public class SecurityConfiguration {

    private final ObjectProvider<GatewayTrustFilter> gatewayTrustFilter;
    private final ObjectProvider<SessionStorePort> sessionStore;
    private final MfeAdapterProperties mfeAdapterProperties;

    public SecurityConfiguration(ObjectProvider<GatewayTrustFilter> gatewayTrustFilter,
                                 ObjectProvider<SessionStorePort> sessionStore,
                                 MfeAdapterProperties mfeAdapterProperties) {
        this.gatewayTrustFilter = gatewayTrustFilter;
        this.sessionStore = sessionStore;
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
                // The MFA uses its own session cookie – no server-side HttpSession needed.
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // CSRF is not applicable for a stateless API gateway layer.
                .csrf(csrf -> csrf.disable())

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
                        .accessDeniedHandler((request, response, e) -> writeScopeDenied(request, response)));

        // Gateway trust: reject requests that don't come through the API Gateway
        if (gatewayTrust != null) {
            http.addFilterBefore(gatewayTrust, UsernamePasswordAuthenticationFilter.class);
        }

        // Sessions: turn a valid MFA session into an Authentication
        SessionStorePort store = sessionStore.getIfAvailable();
        if (store != null) {
            http.addFilterBefore(new SessionAuthenticationFilter(
                    store, mfeAdapterProperties.getSession().getCookieName()),
                    UsernamePasswordAuthenticationFilter.class);
        }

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
