package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login.WebAddress;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.UpstreamFailures;
import org.springframework.beans.BeanUtils;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientProperties;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientPropertiesMapper;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.SupplierClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.oidc.OidcScopes;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The client registration of the login, from Spring Boot's
 * {@code spring.security.oauth2.client.*} properties.
 *
 * <p>What the properties themselves say is checked at startup.
 * The OIDC Provider's discovery document is fetched at the first login, and again
 * after a failure, so the MFA also starts while the provider is down.
 */
public final class LoginClientRegistrations {

    private static final String REGISTRATION = "spring.security.oauth2.client.registration";

    private LoginClientRegistrations() {
    }

    /**
     * @param properties the configured registration and its provider
     * @return a repository that asks the provider for its addresses when it is first used
     * @throws InvalidConfigurationPropertyValueException when the login can't work with the properties
     */
    static ClientRegistrationRepository of(OAuth2ClientProperties properties) {
        OAuth2ClientProperties login = withLoginOnly(properties);
        check(login.getRegistration());
        return new SupplierClientRegistrationRepository(() -> discover(login));
    }

    /**
     * The registration of the login: an MFA has exactly one.
     *
     * @param clientRegistrations Spring Security's repository, which must be iterable
     * @return its only registration
     */
    @SuppressWarnings("unchecked")
    public static ClientRegistration only(ClientRegistrationRepository clientRegistrations) {
        return ((Iterable<ClientRegistration>) clientRegistrations).iterator().next();
    }

    // Other registrations, such as the token exchange's, are none of the login's business
    private static OAuth2ClientProperties withLoginOnly(OAuth2ClientProperties properties) {
        OAuth2ClientProperties login = new OAuth2ClientProperties();
        login.getProvider().putAll(properties.getProvider());
        properties.getRegistration().forEach((id, registration) -> {
            String grantType = registration.getAuthorizationGrantType();
            if (grantType == null || AuthorizationGrantType.AUTHORIZATION_CODE.getValue().equals(grantType)) {
                login.getRegistration().put(id, withAuthorizationCode(registration));
            }
        });
        return login;
    }

    // Spring Boot defaults the grant type only for a provider that it discovers, or knows;
    // the login's is authorization_code whatever the provider. A copy: the application's properties stay as they are
    private static OAuth2ClientProperties.Registration withAuthorizationCode(OAuth2ClientProperties.Registration registration) {
        OAuth2ClientProperties.Registration login = new OAuth2ClientProperties.Registration();
        BeanUtils.copyProperties(registration, login);
        login.setAuthorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE.getValue());
        return login;
    }

    private static void check(Map<String, OAuth2ClientProperties.Registration> registrations) {
        if (registrations.size() != 1) {
            throw new InvalidConfigurationPropertyValueException(REGISTRATION, registrations.keySet(),
                    "the login needs exactly one client registration with the grant type authorization_code, which is the default");
        }
        String id = registrations.keySet().iterator().next();
        OAuth2ClientProperties.Registration registration = registrations.get(id);

        // Not derived from the request: its Host header is the caller's choice
        String redirectUri = registration.getRedirectUri();
        if (redirectUri == null || WebAddress.parse(redirectUri).filter(WebAddress::isAbsolute).isEmpty()) {
            throw new InvalidConfigurationPropertyValueException(REGISTRATION + "." + id + ".redirect-uri", redirectUri,
                    "the login needs the absolute http(s) address at which the browser reaches /auth/callback");
        }
        Set<String> scope = registration.getScope();
        if (scope == null || !scope.contains(OidcScopes.OPENID)) {
            throw new InvalidConfigurationPropertyValueException(REGISTRATION + "." + id + ".scope", scope,
                    "the login needs the scope openid, with which the provider issues an ID token");
        }
    }

    private static InMemoryClientRegistrationRepository discover(OAuth2ClientProperties properties) {
        try {
            return new InMemoryClientRegistrationRepository(List.copyOf(
                    new OAuth2ClientPropertiesMapper(properties).asClientRegistrations().values()));
        } catch (RuntimeException e) {
            throw UpstreamFailures.of("OIDC provider", e);
        }
    }
}
