package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientProperties;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The login's registration, from Spring Boot's {@code spring.security.oauth2.client.*}: worked out
 * when the login first needs it, not at startup.
 */
@DisplayName("LoginClientRegistrations")
class LoginClientRegistrationsTest {

    @Test
    @DisplayName("the login's registration, with its provider's addresses, and not the token exchange's")
    void loginRegistration() {
        OAuth2ClientProperties properties = properties();
        OAuth2ClientProperties.Provider provider = new OAuth2ClientProperties.Provider();
        provider.setAuthorizationUri("https://idp.example.com/authorize");
        provider.setTokenUri("https://idp.example.com/token");
        provider.setJwkSetUri("https://idp.example.com/keys");
        properties.getProvider().put("idp", provider);

        ClientRegistrationRepository registrations = LoginClientRegistrations.of(properties);

        ClientRegistration login = LoginClientRegistrations.only(registrations);
        assertThat(login.getRegistrationId()).isEqualTo("oidc");
        assertThat(login.getProviderDetails().getAuthorizationUri()).isEqualTo("https://idp.example.com/authorize");
        assertThat(login.getProviderDetails().getTokenUri()).isEqualTo("https://idp.example.com/token");
        assertThat(registrations.findByRegistrationId("authz")).isNull();
    }

    @Test
    @DisplayName("a login registration without a grant type → authorization_code, also without issuer-uri, and the application's properties left alone")
    void defaultGrantType() {
        OAuth2ClientProperties properties = properties();
        OAuth2ClientProperties.Provider provider = new OAuth2ClientProperties.Provider();
        provider.setAuthorizationUri("https://idp.example.com/authorize");
        provider.setTokenUri("https://idp.example.com/token");
        provider.setJwkSetUri("https://idp.example.com/keys");
        properties.getProvider().put("idp", provider);

        ClientRegistration login = LoginClientRegistrations.only(LoginClientRegistrations.of(properties));

        assertThat(login.getAuthorizationGrantType()).isEqualTo(AuthorizationGrantType.AUTHORIZATION_CODE);
        assertThat(properties.getRegistration().get("oidc").getAuthorizationGrantType()).isNull();
    }

    @Test
    @DisplayName("a provider that can't be reached for its discovery document → 503 at the login, not at startup")
    void providerUnreachable() {
        OAuth2ClientProperties properties = properties();
        OAuth2ClientProperties.Provider provider = new OAuth2ClientProperties.Provider();
        // Nothing listens here
        provider.setIssuerUri("http://localhost:1");
        properties.getProvider().put("idp", provider);

        ClientRegistrationRepository registrations = LoginClientRegistrations.of(properties);

        assertThatThrownBy(() -> registrations.findByRegistrationId("oidc"))
                .isInstanceOf(UpstreamUnavailableException.class);
    }

    // The login's registration, without a grant type and with a provider of another name, next to the token exchange's
    private static OAuth2ClientProperties properties() {
        OAuth2ClientProperties properties = new OAuth2ClientProperties();
        OAuth2ClientProperties.Registration login = new OAuth2ClientProperties.Registration();
        login.setClientId("an-mfa");
        login.setProvider("idp");
        login.setScope(Set.of("openid"));
        login.setRedirectUri("https://mfe.example.com/auth/callback");
        properties.getRegistration().put("oidc", login);
        OAuth2ClientProperties.Registration exchange = new OAuth2ClientProperties.Registration();
        exchange.setAuthorizationGrantType(AuthorizationGrantType.TOKEN_EXCHANGE.getValue());
        exchange.setClientId("an-mfa");
        properties.getRegistration().put("authz", exchange);
        return properties;
    }
}
