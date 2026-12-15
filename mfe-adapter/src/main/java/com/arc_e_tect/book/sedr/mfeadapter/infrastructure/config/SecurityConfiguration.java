package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.AuthenticateUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.dto.ErrorResponse;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.ApiKeyValidationFilter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.SessionAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.json.JsonMapper;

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
 *   <li>{@code /auth/**} (login, callback, logout) is public: it is how a user gets a session.</li>
 *   <li>Every other request requires a valid MFA session when
 *       {@code mfe-adapter.session.required=true} (the default), and is
 *       public otherwise.</li>
 * </ul>
 * A request that needs a session and has none gets {@code 401 Unauthorized}
 * with an {@link ErrorResponse} body.
 *
 * <p>Imported by {@link MfeAdapterAutoConfiguration}.
 * The chain steps aside when the application defines its own
 * {@link SecurityFilterChain}; without sessions
 * ({@code mfe-adapter.session.required=false}) it has no
 * {@link SessionAuthenticationFilter}.
 *
 * <p>mTLS is enforced at the server level via {@code server.ssl.client-auth: need}
 * in {@code application.yml}.  This configuration layer handles API-key
 * header validation and session-cookie-based authentication.
 */
@EnableWebSecurity
public class SecurityConfiguration {

    private final ApiKeyValidationFilter apiKeyValidationFilter;
    private final ObjectProvider<AuthenticateUserUseCase> authenticateUserUseCase;
    private final MfeAdapterProperties mfeAdapterProperties;
    private final JsonMapper jsonMapper;

    public SecurityConfiguration(ApiKeyValidationFilter apiKeyValidationFilter,
                                 ObjectProvider<AuthenticateUserUseCase> authenticateUserUseCase,
                                 MfeAdapterProperties mfeAdapterProperties,
                                 JsonMapper jsonMapper) {
        this.apiKeyValidationFilter = apiKeyValidationFilter;
        this.authenticateUserUseCase = authenticateUserUseCase;
        this.mfeAdapterProperties = mfeAdapterProperties;
        this.jsonMapper = jsonMapper;
    }

    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain.class)
    public SecurityFilterChain mfeAdapterSecurityFilterChain(HttpSecurity http) throws Exception {
        boolean sessionRequired = mfeAdapterProperties.getSession().isRequired();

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
                            .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                            // Login, callback and logout are how a user gets and ends a session
                            .requestMatchers("/auth/**").permitAll();
                    if (sessionRequired) {
                        // Everything else requires a valid MFA session
                        auth.anyRequest().authenticated();
                    } else {
                        auth.anyRequest().permitAll();
                    }
                })

                // Without a valid session: 401, not Spring Security's default 403
                .exceptionHandling(exceptions ->
                        exceptions.authenticationEntryPoint(unauthorizedEntryPoint()))

                // Custom filter: reject requests whose API key was not validated by the AG
                .addFilterBefore(apiKeyValidationFilter,
                        UsernamePasswordAuthenticationFilter.class);

        // Turn a valid MFA session into an Authentication
        AuthenticateUserUseCase useCase = authenticateUserUseCase.getIfAvailable();
        if (useCase != null) {
            http.addFilterAfter(new SessionAuthenticationFilter(
                    useCase, mfeAdapterProperties.getSession().getCookieName()), ApiKeyValidationFilter.class);
        }

        return http.build();
    }

    private AuthenticationEntryPoint unauthorizedEntryPoint() {
        return (request, response, authException) -> {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            jsonMapper.writeValue(response.getOutputStream(), ErrorResponse.of(
                    HttpStatus.UNAUTHORIZED.value(), "unauthorized",
                    "A valid session is required", request.getRequestURI()));
        };
    }
}
