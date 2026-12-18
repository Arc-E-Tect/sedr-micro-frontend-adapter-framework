package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.UserTokenRefreshPort;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MutualTls;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.OutboundHttpClients;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.SessionInnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.ValidUserToken;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.AuthorizationServiceAdapter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.session.SessionRepository;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Optional;

/**
 * The token-exchange capability, {@code mfe-adapter.security.token-exchange.enabled=true}:
 * exchanges the session's user token for an inner token at the Authorization Service
 * (RFC 8693), keeps that in the session until shortly before it expires, and refreshes
 * the user token when it expires.
 *
 * <p>The client is configured with Spring Boot's {@code spring.security.oauth2.client.*}:
 * the registration with the grant type of RFC 8693, next to the login's.
 *
 * <p>Requires the session capability; without it the application does not start.
 * An {@link InnerTokenServicePort} bean of the application replaces the default.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "mfe-adapter.security.token-exchange", name = "enabled", havingValue = "true")
@EnableConfigurationProperties({MfeAdapterProperties.class, OAuth2ClientProperties.class})
public class TokenExchangeAutoConfiguration {

    public TokenExchangeAutoConfiguration(MfeAdapterProperties mfeAdapterProperties) {
        Prerequisites.require(mfeAdapterProperties.getSecurity().getSession().isEnabled(),
                "mfe-adapter.security.token-exchange.enabled", "mfe-adapter.security.session.enabled");
    }

    @Bean
    @ConditionalOnMissingBean
    public InnerTokenServicePort innerTokenServicePort(
            @Qualifier("authorizationServiceWebClient") WebClient authorizationServiceWebClient,
            OAuth2ClientProperties oAuth2ClientProperties,
            MfeAdapterProperties mfeAdapterProperties,
            OutboundHttpClients httpClients) {
        ClientRegistration exchange = TokenExchangeClientRegistration.of(oAuth2ClientProperties);
        if (mfeAdapterProperties.getSecurity().getMtls().isEnabled()) {
            requireMutualTls(oAuth2ClientProperties, exchange, httpClients);
        }
        return new AuthorizationServiceAdapter(authorizationServiceWebClient, exchange,
                mfeAdapterProperties.getAuthorizationService().getAudience());
    }

    // Both addresses of the Authorization Service, under the provider's own properties
    private static void requireMutualTls(OAuth2ClientProperties properties, ClientRegistration exchange,
                                         OutboundHttpClients httpClients) {
        String provider = "spring.security.oauth2.client.provider."
                + providerId(properties, exchange.getRegistrationId()) + ".";
        ClientRegistration.ProviderDetails details = exchange.getProviderDetails();
        MutualTls.require(OutboundHttpClients.AUTHORIZATION_SERVICE, provider + "token-uri",
                details.getTokenUri(), httpClients);
        MutualTls.require(OutboundHttpClients.AUTHORIZATION_SERVICE, provider + "jwk-set-uri",
                details.getJwkSetUri(), httpClients);
    }

    private static String providerId(OAuth2ClientProperties properties, String registrationId) {
        String provider = properties.getRegistration().get(registrationId).getProvider();
        return provider != null ? provider : registrationId;
    }

    /** Keeps the inner token in the session, whichever {@link InnerTokenServicePort} it comes from. */
    @Bean
    @ConditionalOnMissingBean
    public SessionInnerToken sessionInnerToken(SessionRepository<?> sessions, HttpServletRequest currentRequest) {
        return new SessionInnerToken(sessions, currentRequest);
    }

    /** Keeps an expired user token from reaching the Authorization Service. */
    @Bean
    @ConditionalOnMissingBean
    public ValidUserToken validUserToken(SessionRepository<?> sessions, ObjectProvider<UserTokenRefreshPort> refresh) {
        return new ValidUserToken(sessions, Optional.ofNullable(refresh.getIfAvailable()));
    }
}
