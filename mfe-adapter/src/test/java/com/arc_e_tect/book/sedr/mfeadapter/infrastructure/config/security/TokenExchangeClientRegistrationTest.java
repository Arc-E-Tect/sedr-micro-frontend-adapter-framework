package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientProperties;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The registration of the token exchange, from Spring Boot's {@code spring.security.oauth2.client.*}.
 */
@DisplayName("TokenExchangeClientRegistration")
class TokenExchangeClientRegistrationTest {

    @Test
    @DisplayName("the registration with the grant type of RFC 8693, with its provider's token endpoint and keys")
    void registration() {
        OAuth2ClientProperties properties = new OAuth2ClientProperties();
        OAuth2ClientProperties.Registration exchange = new OAuth2ClientProperties.Registration();
        exchange.setAuthorizationGrantType(AuthorizationGrantType.TOKEN_EXCHANGE.getValue());
        exchange.setClientId("an-mfa");
        exchange.setProvider("authz-service");
        properties.getRegistration().put("authz", exchange);
        OAuth2ClientProperties.Provider provider = new OAuth2ClientProperties.Provider();
        provider.setTokenUri("https://authz.example.com/token");
        provider.setJwkSetUri("https://authz.example.com/keys");
        properties.getProvider().put("authz-service", provider);

        ClientRegistration registration = TokenExchangeClientRegistration.of(properties);

        assertThat(registration.getRegistrationId()).isEqualTo("authz");
        assertThat(registration.getAuthorizationGrantType()).isEqualTo(AuthorizationGrantType.TOKEN_EXCHANGE);
        assertThat(registration.getProviderDetails().getTokenUri()).isEqualTo("https://authz.example.com/token");
        assertThat(registration.getProviderDetails().getJwkSetUri()).isEqualTo("https://authz.example.com/keys");
    }
}
