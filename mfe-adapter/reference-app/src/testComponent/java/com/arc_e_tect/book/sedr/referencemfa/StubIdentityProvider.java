package com.arc_e_tect.book.sedr.referencemfa;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.http.Cookie;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * An OpenID Connect provider for tests: WireMock with a discovery document, signing
 * keys, a token endpoint that hands out signed ID tokens, and the user-info and
 * revocation endpoints.
 * The MFA's own client talks to it; nothing in the MFA is mocked.
 *
 * <p>It plays the browser too: {@link #login} follows the redirects of a login.
 */
final class StubIdentityProvider {

    static final String CLIENT_ID = "reference-mfa";
    static final String CLIENT_SECRET = "test-secret";
    static final String REDIRECT_URI = "https://mfe.example.com/auth/callback";
    static final String ACCESS_TOKEN = "user-token";
    static final String SUBJECT = "jdoe";

    private static final String ISSUER = "/realms/demo";
    private static final String DISCOVERY = ISSUER + "/.well-known/openid-configuration";
    // Addresses no provider prescribes: only the discovery document leads to them
    private static final String AUTHORIZE = ISSUER + "/endpoints/authorize";
    private static final String TOKEN = ISSUER + "/endpoints/token";
    private static final String KEYS = ISSUER + "/endpoints/keys";
    private static final String USER_INFO = ISSUER + "/endpoints/userinfo";
    private static final String REVOKE = ISSUER + "/endpoints/revoke";
    private static final String END_SESSION = ISSUER + "/endpoints/logout";
    static final String BACK_CHANNEL_LOGOUT_EVENT = "http://schemas.openid.net/event/backchannel-logout";
    static final String PROVIDER_SESSION = "provider-session-1";

    private final WireMockServer server = new WireMockServer(wireMockConfig().dynamicPort());
    private final RSAKey signingKey = newKey();
    private String lifetime = "";
    private String refreshToken = "";
    private String providerSession = PROVIDER_SESSION;
    private boolean endSession = true;
    private String lastIdToken;

    /** Starts the provider, when it isn't running, and points the MFA's login to it. */
    void register(DynamicPropertyRegistry registry) {
        if (!server.isRunning()) {
            server.start();
        }
        registry.add("spring.security.oauth2.client.provider.oidc.issuer-uri", this::issuerUri);
        registry.add("spring.security.oauth2.client.registration.oidc.client-id", () -> CLIENT_ID);
        registry.add("spring.security.oauth2.client.registration.oidc.client-secret", () -> CLIENT_SECRET);
        registry.add("spring.security.oauth2.client.registration.oidc.redirect-uri", () -> REDIRECT_URI);
    }

    void stop() {
        server.stop();
    }

    String issuerUri() {
        return server.baseUrl() + ISSUER;
    }

    String authorizationUri() {
        return server.baseUrl() + AUTHORIZE;
    }

    String endSessionUri() {
        return server.baseUrl() + END_SESSION;
    }

    /** Every endpoint works, and no request has been made. */
    void reset() {
        server.resetAll();
        providerSession = PROVIDER_SESSION;
        endSession = true;
        loginGrants(600L, null);
        discoveryNames(issuerUri());
        server.stubFor(get(urlPathEqualTo(KEYS)).willReturn(okJson(new JWKSet(signingKey.toPublicJWK()).toString())));
        server.stubFor(get(urlPathEqualTo(USER_INFO)).willReturn(okJson("{\"sub\":\"" + SUBJECT + "\"}")));
        server.stubFor(post(urlPathEqualTo(REVOKE)).willReturn(aResponse().withStatus(200)));
    }

    // -----------------------------------------------------------------
    // Failures
    // -----------------------------------------------------------------

    void discoveryIsUnreachable() {
        server.stubFor(get(urlPathEqualTo(DISCOVERY))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
    }

    /** The discovery document names this issuer, instead of the address it is found at. */
    void discoveryNames(String issuer) {
        server.stubFor(get(urlPathEqualTo(DISCOVERY)).willReturn(okJson("""
                {"issuer":"%s",
                 "authorization_endpoint":"%s",
                 "token_endpoint":"%s",
                 "jwks_uri":"%s",
                 "userinfo_endpoint":"%s",
                 "revocation_endpoint":"%s",
                 %s
                 "backchannel_logout_supported":true,
                 "backchannel_logout_session_supported":true,
                 "response_types_supported":["code"],
                 "subject_types_supported":["public"],
                 "id_token_signing_alg_values_supported":["RS256"],
                 "code_challenge_methods_supported":["S256"]}""".formatted(issuer, url(AUTHORIZE), url(TOKEN),
                url(KEYS), url(USER_INFO), url(REVOKE),
                endSession ? "\"end_session_endpoint\":\"" + url(END_SESSION) + "\"," : ""))));
    }

    /** The discovery document names no {@code end_session_endpoint}: the provider has no RP-Initiated Logout. */
    void hasNoEndSessionEndpoint() {
        endSession = false;
        discoveryNames(issuerUri());
    }

    /** The logins from here on get an ID token with this {@code sid}: a session of their own at the provider. */
    void nextLoginsHaveProviderSession(String sid) {
        providerSession = sid;
    }

    void revocationAnswers(ResponseDefinitionBuilder answer) {
        server.stubFor(post(urlPathEqualTo(REVOKE)).willReturn(answer));
    }

    void tokenEndpointAnswers(ResponseDefinitionBuilder answer) {
        server.stubFor(post(urlPathEqualTo(TOKEN)).willReturn(answer));
    }

    void userInfoAnswers(ResponseDefinitionBuilder answer) {
        server.stubFor(get(urlPathEqualTo(USER_INFO)).willReturn(answer));
    }

    void keysAnswer(ResponseDefinitionBuilder answer) {
        server.stubFor(get(urlPathEqualTo(KEYS)).willReturn(answer));
    }

    // -----------------------------------------------------------------
    // Tokens
    // -----------------------------------------------------------------

    /** The token endpoint hands out a valid ID token for this nonce. */
    void grantsTokens(String nonce) {
        grantsTokens(nonce, claims -> claims, signingKey);
    }

    /** The token endpoint hands out an ID token with other claims than it should have. */
    void grantsTokens(String nonce, UnaryOperator<JWTClaimsSet.Builder> change) {
        grantsTokens(nonce, change, signingKey);
    }

    /** The token endpoint hands out an ID token signed with a key that isn't the provider's. */
    void grantsTokensSignedByAnother(String nonce) {
        RSAKey another = new RSAKey.Builder(newKey()).keyID(signingKey.getKeyID()).build();
        grantsTokens(nonce, claims -> claims, another);
    }

    /**
     * What a login gets next to the access token.
     *
     * @param expiresIn    the access token's lifetime in seconds; {@code null} when the provider doesn't say
     * @param refreshToken the refresh token; {@code null} for none
     */
    void loginGrants(Long expiresIn, String refreshToken) {
        this.lifetime = expiresIn == null ? "" : "\"expires_in\":" + expiresIn + ",";
        this.refreshToken = refreshToken == null ? "" : "\"refresh_token\":\"" + refreshToken + "\",";
    }

    /** The token endpoint's answer to a refresh, whatever the answer to a login is. */
    void refreshAnswers(ResponseDefinitionBuilder answer) {
        server.stubFor(post(urlPathEqualTo(TOKEN)).atPriority(1)
                .withFormParam("grant_type", equalTo("refresh_token")).willReturn(answer));
    }

    /** A refresh gets this access token, and this refresh token unless it is {@code null}. */
    static ResponseDefinitionBuilder refreshedTokens(String accessToken, long expiresIn, String refreshToken) {
        return okJson("""
                {"access_token":"%s","token_type":"Bearer","expires_in":%d%s}""".formatted(accessToken, expiresIn,
                refreshToken == null ? "" : ",\"refresh_token\":\"" + refreshToken + "\""));
    }

    private void grantsTokens(String nonce, UnaryOperator<JWTClaimsSet.Builder> change, RSAKey key) {
        Instant now = Instant.now();
        JWTClaimsSet claims = change.apply(new JWTClaimsSet.Builder()
                .issuer(issuerUri())
                .subject(SUBJECT)
                .audience(CLIENT_ID)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .claim("sid", providerSession)
                .claim("nonce", nonce)).build();
        lastIdToken = sign(claims, key);
        tokenEndpointAnswers(okJson("""
                {"access_token":"%s","token_type":"Bearer",%s%s"scope":"openid","id_token":"%s"}"""
                .formatted(ACCESS_TOKEN, lifetime, refreshToken, lastIdToken)));
    }

    /** The ID token of the last login. */
    String lastIdToken() {
        return lastIdToken;
    }

    /**
     * A logout token (OpenID Connect Back-Channel Logout 1.0) for {@link #SUBJECT} and {@link #PROVIDER_SESSION},
     * signed by the provider, with the claims this changes.
     */
    String logoutToken(UnaryOperator<JWTClaimsSet.Builder> change) {
        return logoutToken(change, signingKey);
    }

    /** A logout token signed with a key that isn't the provider's. */
    String logoutTokenSignedByAnother() {
        return logoutToken(claims -> claims, new RSAKey.Builder(newKey()).keyID(signingKey.getKeyID()).build());
    }

    private String logoutToken(UnaryOperator<JWTClaimsSet.Builder> change, RSAKey key) {
        Instant now = Instant.now();
        JWTClaimsSet claims = change.apply(new JWTClaimsSet.Builder()
                .issuer(issuerUri())
                .subject(SUBJECT)
                .audience(CLIENT_ID)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(120)))
                .jwtID(java.util.UUID.randomUUID().toString())
                .claim("sid", PROVIDER_SESSION)
                .claim("events", Map.of(BACK_CHANNEL_LOGOUT_EVENT, Map.of()))).build();
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID())
                    .type(new com.nimbusds.jose.JOSEObjectType("logout+jwt")).build(), claims);
            jwt.sign(new RSASSASigner(key));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sign(JWTClaimsSet claims, RSAKey key) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
            jwt.sign(new RSASSASigner(key));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("signing-key").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    // -----------------------------------------------------------------
    // What the MFA asked for
    // -----------------------------------------------------------------

    List<LoggedRequest> tokenRequests() {
        return server.findAll(postRequestedFor(urlPathEqualTo(TOKEN)));
    }

    List<LoggedRequest> refreshRequests() {
        return server.findAll(postRequestedFor(urlPathEqualTo(TOKEN))
                .withFormParam("grant_type", equalTo("refresh_token")));
    }

    List<LoggedRequest> revocationRequests() {
        return server.findAll(postRequestedFor(urlPathEqualTo(REVOKE)));
    }

    /** The form parameters of a request to the provider, decoded. */
    static Map<String, String> form(LoggedRequest request) {
        return decoded(UriComponentsBuilder.newInstance().query(request.getBodyAsString()).build().getQueryParams());
    }

    // -----------------------------------------------------------------
    // The browser
    // -----------------------------------------------------------------

    /**
     * The start of a login: where the MFA sends the browser, and the cookies that the browser keeps.
     *
     * @param location   the redirect to the provider
     * @param parameters the redirect's query parameters, decoded
     * @param cookies    the browser's cookies from here on
     */
    record Start(String location, Map<String, String> parameters, Cookie[] cookies) {

        String state() {
            return parameters.get("state");
        }

        String nonce() {
            return parameters.get("nonce");
        }
    }

    /** Opens {@code /auth/login} in a browser with these cookies. */
    static Start start(MockMvc mockMvc, String redirectUri, Cookie... cookies) throws Exception {
        var request = MockMvcRequestBuilders.get("/auth/login");
        if (redirectUri != null) {
            request.queryParam("redirect_uri", redirectUri);
        }
        MockHttpServletResponse response = mockMvc.perform(withCookies(request, cookies)).andReturn().getResponse();
        assertThat(response.getStatus()).as("status of /auth/login").isEqualTo(302);
        String location = response.getHeader(HttpHeaders.LOCATION);
        // As a browser does: what the response sets replaces what it had, and the rest stays
        Map<String, Cookie> kept = new LinkedHashMap<>();
        Stream.of(cookies, response.getCookies()).flatMap(Stream::of)
                .forEach(cookie -> kept.put(cookie.getName(), cookie));
        return new Start(location,
                decoded(UriComponentsBuilder.fromUriString(location).build().getQueryParams()), kept.values().toArray(Cookie[]::new));
    }

    /** Logs in as {@link #SUBJECT} and returns the MFA's answer to the callback. */
    MockHttpServletResponse login(MockMvc mockMvc, String redirectUri, Cookie... cookies) throws Exception {
        Start start = start(mockMvc, redirectUri, cookies);
        grantsTokens(start.nonce());
        return mockMvc.perform(callback(start).queryParam("code", "code").queryParam("state", start.state()))
                .andReturn().getResponse();
    }

    /** The callback of the browser that started this login, still without parameters. */
    static MockHttpServletRequestBuilder callback(Start start) {
        return withCookies(MockMvcRequestBuilders.get("/auth/callback"), start.cookies());
    }

    static MockHttpServletRequestBuilder withCookies(MockHttpServletRequestBuilder request, Cookie... cookies) {
        return cookies.length > 0 ? request.cookie(cookies) : request;
    }

    private static Map<String, String> decoded(MultiValueMap<String, String> parameters) {
        Map<String, String> decoded = new HashMap<>();
        parameters.toSingleValueMap().forEach((name, value) ->
                decoded.put(name, value == null ? "" : URLDecoder.decode(value, StandardCharsets.UTF_8)));
        return decoded;
    }

    private String url(String path) {
        return server.baseUrl() + path;
    }
}
