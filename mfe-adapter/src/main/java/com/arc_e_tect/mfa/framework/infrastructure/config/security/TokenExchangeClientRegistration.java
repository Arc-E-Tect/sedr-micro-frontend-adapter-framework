package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login.WebAddress;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientProperties;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientPropertiesMapper;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The client registration of the token exchange, from Spring Boot's
 * {@code spring.security.oauth2.client.*} properties: the only one with the grant type
 * of RFC 8693.
 *
 * <p>The addresses are configured, not discovered, so every connection to the
 * Authorization Service goes through the framework's own client, with mTLS when that is on.
 */
final class TokenExchangeClientRegistration {

    private static final String CLIENT = "spring.security.oauth2.client.";
    private static final String GRANT_TYPE = AuthorizationGrantType.TOKEN_EXCHANGE.getValue();

    private TokenExchangeClientRegistration() {
    }

    /**
     * @param properties the configured registrations and providers
     * @return the registration of the token exchange
     * @throws InvalidConfigurationPropertyValueException when the exchange can't work with the properties
     */
    static ClientRegistration of(OAuth2ClientProperties properties) {
        List<Map.Entry<String, OAuth2ClientProperties.Registration>> registrations =
                properties.getRegistration().entrySet().stream()
                        .filter(entry -> GRANT_TYPE.equals(entry.getValue().getAuthorizationGrantType()))
                        .toList();
        if (registrations.size() != 1) {
            throw new InvalidConfigurationPropertyValueException(CLIENT + "registration",
                    registrations.stream().map(Map.Entry::getKey).toList(),
                    "the token exchange needs exactly one client registration with the grant type " + GRANT_TYPE);
        }
        String id = registrations.getFirst().getKey();
        OAuth2ClientProperties.Registration registration = registrations.getFirst().getValue();
        String providerId = Optional.ofNullable(registration.getProvider()).orElse(id);
        OAuth2ClientProperties.Provider configured =
                properties.getProvider().getOrDefault(providerId, new OAuth2ClientProperties.Provider());

        OAuth2ClientProperties.Provider provider = new OAuth2ClientProperties.Provider();
        provider.setTokenUri(address(providerId, "token-uri", configured.getTokenUri(),
                "the token exchange needs the absolute http(s) address of the token endpoint"));
        provider.setJwkSetUri(address(providerId, "jwk-set-uri", configured.getJwkSetUri(),
                "the token exchange needs the absolute http(s) address of the keys that check the inner token"));

        OAuth2ClientProperties exchange = new OAuth2ClientProperties();
        exchange.getRegistration().put(id, registration);
        exchange.getProvider().put(providerId, provider);
        return new OAuth2ClientPropertiesMapper(exchange).asClientRegistrations().get(id);
    }

    private static String address(String providerId, String property, String value, String reason) {
        if (value == null || WebAddress.parse(value).filter(WebAddress::isAbsolute).isEmpty()) {
            throw new InvalidConfigurationPropertyValueException(
                    CLIENT + "provider." + providerId + "." + property, value, reason);
        }
        return value;
    }
}
