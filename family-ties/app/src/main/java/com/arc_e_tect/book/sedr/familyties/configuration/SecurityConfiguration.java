package com.arc_e_tect.book.sedr.familyties.configuration;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationEntryPointFailureHandler;
import org.springframework.web.client.RestOperations;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * The check of the inner token, which {@code familyties.security.enabled=true} switches on.
 *
 * <p>The inner token is an access token of the Authorization Service: a signed JWT (RFC 9068) in the
 * {@code Authorization} header, with the user's roles in its {@code roles} claim.
 * The role {@code READER} allows every {@code GET}, and {@code EDITOR} allows everything.
 *
 * <p>The keys that check the token come from the Authorization Service's {@code jwk-set-uri}, through
 * Spring Boot's HTTP client settings: {@code spring.http.clients.ssl.bundle} gives the connection a
 * client certificate, for an Authorization Service that requires mutual TLS, and the CAs it trusts.
 *
 * <p>Without the switch the microservice answers everybody.
 */
@Configuration
public class SecurityConfiguration {

    private static final String READER = "READER";
    private static final String EDITOR = "EDITOR";

    @Configuration
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnBooleanProperty(name = "familyties.security.enabled", havingValue = false, matchIfMissing = true)
    static class Off {

        // Without a filter chain of our own, Spring Security would ask for a login
        @Bean
        SecurityFilterChain openToEverybody(HttpSecurity http) throws Exception {
            return http
                    .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                    .csrf(AbstractHttpConfigurer::disable)
                    .headers(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .build();
        }
    }

    @Configuration
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnBooleanProperty("familyties.security.enabled")
    static class On {

        private static final String JWT_PROPERTIES = "spring.security.oauth2.resourceserver.jwt.";

        @Bean
        SecurityFilterChain onlyWithInnerToken(HttpSecurity http,
                @Qualifier("handlerExceptionResolver") HandlerExceptionResolver problems) throws Exception {
            AuthenticationEntryPoint noValidToken = noValidToken(problems);
            return http
                    .authorizeHttpRequests(requests -> requests
                            // The request was already checked before it was dispatched to the error page
                            .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                            .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                            .requestMatchers(HttpMethod.GET).hasAnyRole(READER, EDITOR)
                            .anyRequest().hasRole(EDITOR))
                    // Another site can't make a browser send the inner token, so CSRF doesn't apply
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .oauth2ResourceServer(resourceServer -> resourceServer
                            .jwt(jwt -> jwt.jwtAuthenticationConverter(userWithRoles()))
                            .authenticationEntryPoint(noValidToken)
                            .accessDeniedHandler(roleMissing(problems))
                            .withObjectPostProcessor(answeringFailuresWith(noValidToken)))
                    .build();
        }

        /**
         * Accepts only access tokens for this microservice: signed with a key of the Authorization
         * Service, not expired, from the right issuer and for one of the right audiences.
         * The keys come with the HTTP client of {@code spring.http.clients.*}.
         */
        @Bean
        JwtDecoder innerTokenDecoder(OAuth2ResourceServerProperties properties, ClientHttpRequestFactory httpClient) {
            OAuth2ResourceServerProperties.Jwt jwt = properties.getJwt();
            String jwkSetUri = required("jwk-set-uri", jwt.getJwkSetUri());
            String issuer = required("issuer-uri", jwt.getIssuerUri());
            List<String> audiences = required("audiences", jwt.getAudiences());

            // A RestTemplate, which Spring Framework 7.1 marks for removal: Spring Security 7.2's decoder takes only
            // RestOperations, so the removal gate lets this one use pass (#103 switches once it takes a RestClient)
            @SuppressWarnings("removal")
            RestOperations keys = new RestTemplate(httpClient);
            // The validator checks the type: at+jwt, which the decoder itself would refuse
            NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri)
                    .restOperations(keys)
                    .validateType(false)
                    .build();
            decoder.setJwtValidator(JwtValidators.createAtJwtValidator()
                    .issuer(issuer)
                    .validators(validators -> validators.put(JwtClaimNames.AUD, oneOf(audiences)))
                    .build());
            return decoder;
        }

        private static JwtClaimValidator<Collection<String>> oneOf(List<String> audiences) {
            return new JwtClaimValidator<>(JwtClaimNames.AUD,
                    audience -> audience != null && !Collections.disjoint(audience, audiences));
        }

        private static String required(String name, String value) {
            return required(name, value == null || value.isBlank() ? List.of() : List.of(value)).getFirst();
        }

        private static List<String> required(String name, List<String> values) {
            if (values == null || values.isEmpty()) {
                throw new InvalidConfigurationPropertyValueException(JWT_PROPERTIES + name, values,
                        "familyties.security.enabled=true needs it");
            }
            return values;
        }

        private static JwtAuthenticationConverter userWithRoles() {
            JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
            roles.setAuthoritiesClaimName("roles");
            roles.setAuthorityPrefix("ROLE_");
            JwtAuthenticationConverter user = new JwtAuthenticationConverter();
            user.setJwtGrantedAuthoritiesConverter(roles);
            return user;
        }

        // Spring Security sets the status and the WWW-Authenticate header (RFC 6750), and
        // RestExceptionHandler writes the problem details. A token that can't be checked, because the
        // keys can't be fetched, says nothing about the token, so that answer has no such header.
        private static AuthenticationEntryPoint noValidToken(HandlerExceptionResolver problems) {
            AuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();
            return (request, response, exception) -> {
                if (!(exception instanceof AuthenticationServiceException)) {
                    bearer.commence(request, response, exception);
                }
                problems.resolveException(request, response, null, exception);
            };
        }

        private static AccessDeniedHandler roleMissing(HandlerExceptionResolver problems) {
            AccessDeniedHandler bearer = new BearerTokenAccessDeniedHandler();
            return (request, response, exception) -> {
                bearer.handle(request, response, exception);
                problems.resolveException(request, response, null, exception);
            };
        }

        // By default the filter throws the exception of a check that failed, which ends in an empty 500
        private static ObjectPostProcessor<BearerTokenAuthenticationFilter> answeringFailuresWith(
                AuthenticationEntryPoint entryPoint) {
            AuthenticationEntryPointFailureHandler handler = new AuthenticationEntryPointFailureHandler(entryPoint);
            handler.setRethrowAuthenticationServiceException(false);
            return new ObjectPostProcessor<>() {
                @Override
                public <F extends BearerTokenAuthenticationFilter> F postProcess(F filter) {
                    filter.setAuthenticationFailureHandler(handler);
                    return filter;
                }
            };
        }
    }
}
