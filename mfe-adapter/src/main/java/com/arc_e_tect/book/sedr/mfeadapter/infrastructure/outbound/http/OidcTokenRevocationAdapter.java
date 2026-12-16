package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.TokenRevocationPort;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security.LoginClientRegistrations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Revokes a user token (RFC 7009) at the {@code revocation_endpoint} of the OIDC
 * Provider's discovery document, as the client that the user logged in with.
 *
 * <p>The endpoint is optional: without one the token stays valid until it expires.
 *
 * <p>When the provider can't be reached, the adapter raises an
 * {@link com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException};
 * when it answers with an error status, a
 * {@link com.arc_e_tect.book.sedr.mfeadapter.application.exception.BadUpstreamResponseException}.
 */
public class OidcTokenRevocationAdapter implements TokenRevocationPort {

    private static final Logger log = LoggerFactory.getLogger(OidcTokenRevocationAdapter.class);

    private final WebClient webClient;
    private final ClientRegistrationRepository clientRegistrations;

    public OidcTokenRevocationAdapter(WebClient webClient, ClientRegistrationRepository clientRegistrations) {
        this.webClient = webClient;
        this.clientRegistrations = clientRegistrations;
    }

    @Override
    public void revoke(UserToken userToken) {
        ClientRegistration client = LoginClientRegistrations.only(clientRegistrations);
        Object endpoint = client.getProviderDetails().getConfigurationMetadata().get("revocation_endpoint");
        if (endpoint == null) {
            log.debug("The OIDC provider has no revocation endpoint; the token stays valid until it expires");
            return;
        }
        UpstreamCalls.call("OIDC provider", () -> request(endpoint.toString(), client, userToken)
                .retrieve()
                .toBodilessEntity()
                .block());
        log.debug("Token revoked for subject '{}'", userToken.subject());
    }

    // The client authenticates as it does at the token endpoint
    private WebClient.RequestHeadersSpec<?> request(String endpoint, ClientRegistration client, UserToken userToken) {
        ClientAuthenticationMethod method = client.getClientAuthenticationMethod();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("token", userToken.tokenValue());
        form.add("token_type_hint", "access_token");

        WebClient.RequestBodySpec request = webClient.post().uri(endpoint);
        if (ClientAuthenticationMethod.CLIENT_SECRET_BASIC.equals(method)) {
            // RFC 6749, section 2.3.1: both are form-encoded first
            request.headers(headers -> headers.setBasicAuth(
                    encoded(client.getClientId()), encoded(client.getClientSecret())));
        } else {
            form.add("client_id", client.getClientId());
        }
        if (ClientAuthenticationMethod.CLIENT_SECRET_POST.equals(method)) {
            form.add("client_secret", client.getClientSecret());
        }
        return request.body(BodyInserters.fromFormData(form));
    }

    private static String encoded(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
