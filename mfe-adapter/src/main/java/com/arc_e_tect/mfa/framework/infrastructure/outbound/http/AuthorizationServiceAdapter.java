package com.arc_e_tect.mfa.framework.infrastructure.outbound.http;

import com.arc_e_tect.mfa.framework.domain.exception.BadUpstreamResponseException;
import com.arc_e_tect.mfa.framework.domain.exception.UpstreamUnavailableException;
import com.arc_e_tect.mfa.framework.domain.model.InnerToken;
import com.arc_e_tect.mfa.framework.domain.model.UserToken;
import com.arc_e_tect.mfa.framework.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.mfa.framework.infrastructure.config.security.UserTokens;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.client.endpoint.TokenExchangeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.WebClientReactiveTokenExchangeTokenResponseClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtAudienceValidator;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtTypeValidator;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientException;

import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Exchanges the user token for an inner token with OAuth 2.0 Token Exchange (RFC 8693)
 * at the Authorization Service, with Spring Security's OAuth 2.0 client.
 *
 * <p>The inner token is a signed JWT. Its signature, expiry, type, issuer and audience are
 * checked before anybody sees it (#174), and its claims, such as the user's roles, become the
 * claims of the {@link InnerToken}: it must have one of the configured types, by default that of an
 * access token (RFC 9068), name the configured issuer, and be for the configured audience.
 *
 * <p>Both connections, to the token endpoint and for the keys, use the given
 * {@link WebClient}, which has mTLS when that is on.
 *
 * <p>When the Authorization Service cannot be reached, the adapter raises an
 * {@link UpstreamUnavailableException}, or its subclass for a timeout; when it answers with anything but a valid
 * inner token, a {@link BadUpstreamResponseException}.
 */
public class AuthorizationServiceAdapter implements InnerTokenServicePort {

    private static final Logger log = LoggerFactory.getLogger(AuthorizationServiceAdapter.class);
    private static final String AUTHORIZATION_SERVICE = "authorization service";

    private final ClientRegistration client;
    private final WebClientReactiveTokenExchangeTokenResponseClient tokenEndpoint =
            new WebClientReactiveTokenExchangeTokenResponseClient();
    private final ReactiveJwtDecoder innerTokens;

    /**
     * @param webClient  the client for every connection to the Authorization Service
     * @param client     the MFA's registration there, with the grant type of RFC 8693
     * @param issuer     the issuer that the inner token must name
     * @param audience   the service that the inner token is for: asked for, and required in its {@code aud}
     * @param tokenTypes the types that the inner token may have
     */
    public AuthorizationServiceAdapter(WebClient webClient, ClientRegistration client, String issuer, String audience,
                                       Collection<String> tokenTypes) {
        this.client = client;
        this.tokenEndpoint.setWebClient(webClient);
        this.tokenEndpoint.setParametersCustomizer(
                parameters -> parameters.set(OAuth2ParameterNames.AUDIENCE, audience));
        this.innerTokens = decoder(webClient, client.getProviderDetails().getJwkSetUri(), issuer, audience, tokenTypes);
    }

    @Override
    public InnerToken swapForInnerToken(UserToken userToken) {
        log.debug("Exchanging the user token for an inner token at the Authorization Service");
        OAuth2AccessToken subject = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, userToken.tokenValue(), null, null);
        try {
            OAuth2AccessToken token = tokenEndpoint
                    .getTokenResponse(new TokenExchangeGrantRequest(client, subject, null)).block().getAccessToken();
            Jwt jwt = innerTokens.decode(token.getTokenValue()).block();
            return new InnerToken(token.getTokenValue(),
                    Collections.unmodifiableMap(new LinkedHashMap<>(jwt.getClaims())), expiry(token, jwt));
        } catch (OAuth2AuthorizationException | JwtException | WebClientException | IllegalStateException e) {
            // The decoder raises an IllegalStateException when it can't get the keys
            throw UpstreamFailures.of(AUTHORIZATION_SERVICE, e);
        }
    }

    // The earlier one, when both the answer and the token say when it expires
    private static Instant expiry(OAuth2AccessToken token, Jwt jwt) {
        return Stream.of(UserTokens.expiry(token), jwt.getExpiresAt())
                .filter(Objects::nonNull).min(Instant::compareTo).orElse(null);
    }

    private static ReactiveJwtDecoder decoder(WebClient webClient, String jwkSetUri, String issuer, String audience,
                                              Collection<String> tokenTypes) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withJwkSetUri(jwkSetUri)
                .webClient(webClient)
                // Every algorithm with a public key; the default is only RS256
                .jwsAlgorithms(algorithms -> algorithms.addAll(List.of(SignatureAlgorithm.values())))
                .validateType(false)
                .build();
        // A token without a type never passes: the validator allows none only when told to
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(),
                new JwtTypeValidator(tokenTypes), new JwtIssuerValidator(issuer),
                new JwtAudienceValidator(audience)));
        return decoder;
    }
}
