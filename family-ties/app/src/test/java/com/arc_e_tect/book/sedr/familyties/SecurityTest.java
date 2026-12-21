package com.arc_e_tect.book.sedr.familyties;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * The check of the inner token in the running microservice: with {@code familyties.security.enabled=true}
 * only a user with the right role gets an answer; without it everybody does.
 * The Authorization Service is a stub ({@link StubAuthorizationService}).
 *
 * <p>Each run starts the application anew: the security beans are made when it starts, so a context
 * that Spring kept from an earlier run wouldn't show a change to {@code SecurityConfiguration}, such
 * as one that PIT makes. No other test shares these contexts, so a normal run costs nothing more.
 */
@DirtiesContext
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=jdbc:h2:mem:security-test;DB_CLOSE_DELAY=-1")
@DisplayName("The microservice's security")
class SecurityTest {

    private static final String PERSONS = "/v1/familyties";
    private static final String SMITHS = PERSONS + "/lastnames/Smith";
    private static final String JANE_SMITH = SMITHS + "?firstname=Jane";
    private static final String RELATIONSHIPS = PERSONS + "/relationships";
    private static final String PARENTS = RELATIONSHIPS + "/parent/lastnames/Smith";
    private static final Map<String, String> PERSON = Map.of("firstName", "John", "lastName", "Smith");
    private static final Map<String, String> RELATIONSHIP = Map.of(
            "fromFirstName", "John", "fromLastName", "Smith", "toFirstName", "Jane", "toLastName", "Smith", "type", "parent");

    private static final String INVALID_TOKEN = "A valid inner token is required";
    private static final String ROLE_MISSING = "The user's roles don't allow this request";

    private static final StubAuthorizationService authorizationService = new StubAuthorizationService();
    private static final TestCertificates certificates = TestCertificates.create();
    private static final StubAuthorizationService mutualTlsAuthorizationService =
            StubAuthorizationService.overMutualTls(certificates);

    @AfterAll
    static void stopAuthorizationService() {
        authorizationService.stop();
        mutualTlsAuthorizationService.stop();
    }

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    private RestTestClient client;

    @BeforeEach
    void setUp() {
        client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
        jdbc.update("DELETE FROM relationships");
        jdbc.update("DELETE FROM persons");
        jdbc.update("INSERT INTO persons (id, first_name, last_name) VALUES (RANDOM_UUID(), 'Jane', 'Smith')");
    }

    @Nested
    @TestPropertySource(properties = {
            "familyties.security.enabled=true",
            // info is off by default; exposed here to prove that an opted-in info endpoint needs no token
            "management.endpoints.web.exposure.include=health,info"
    })
    @DisplayName("when it is on")
    class On {

        @DynamicPropertySource
        static void authorizationService(DynamicPropertyRegistry registry) {
            authorizationService.register(registry);
        }

        @BeforeEach
        void setUp() {
            authorizationService.publishesItsKey();
        }

        @ParameterizedTest
        @MethodSource("com.arc_e_tect.book.sedr.familyties.SecurityTest#everyOperation")
        @DisplayName("a request without an inner token gets 401")
        void withoutToken(HttpMethod method, String path, Object body) {
            RestTestClient.ResponseSpec answer = request(method, path, body, null);

            // RFC 6750, section 3: no error code when the request has no token at all
            expectProblem(answer, 401, INVALID_TOKEN, path)
                    .expectHeader().value(HttpHeaders.WWW_AUTHENTICATE,
                            header -> assertThat(header).startsWith("Bearer").doesNotContain("error"));
            assertThat(persons()).containsExactly("Jane");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("com.arc_e_tect.book.sedr.familyties.SecurityTest#invalidTokens")
        @DisplayName("an inner token that isn't valid gets 401, whatever its roles:")
        void invalidToken(String description, Supplier<String> token) {
            RestTestClient.ResponseSpec answer = request(HttpMethod.GET, SMITHS, null, token.get());

            expectProblem(answer, 401, INVALID_TOKEN, SMITHS)
                    .expectHeader().value(HttpHeaders.WWW_AUTHENTICATE,
                            header -> assertThat(header).startsWith("Bearer ").contains("error=\"invalid_token\""));
        }

        @ParameterizedTest
        @MethodSource("com.arc_e_tect.book.sedr.familyties.SecurityTest#everyOperation")
        @DisplayName("a user without roles gets 403")
        void withoutRoles(HttpMethod method, String path, Object body) {
            expectProblem(request(method, path, body, authorizationService.token()), 403, ROLE_MISSING, path);
            expectProblem(request(method, path, body, authorizationService.token("at+jwt", claims -> claims)),
                    403, ROLE_MISSING, path);
            assertThat(persons()).containsExactly("Jane");
        }

        @Test
        @DisplayName("a user with only roles that the microservice doesn't know gets 403")
        void unknownRole() {
            expectProblem(request(HttpMethod.GET, SMITHS, null, authorizationService.token("ASTRONAUT")),
                    403, ROLE_MISSING, SMITHS);
        }

        @ParameterizedTest
        @ValueSource(strings = {"READER", "EDITOR"})
        @DisplayName("a reader and an editor can look up persons and relationships")
        void lookUp(String role) {
            String token = authorizationService.token(role);

            request(HttpMethod.GET, SMITHS, null, token).expectStatus().isOk()
                    .expectBody().jsonPath("$[0].firstName").isEqualTo("Jane");
            // The microservice's own answer: there are no relationships
            request(HttpMethod.GET, PARENTS, null, token).expectStatus().isNotFound();
        }

        @ParameterizedTest
        @MethodSource("com.arc_e_tect.book.sedr.familyties.SecurityTest#everyWrite")
        @DisplayName("a reader who adds or deletes gets 403, and nothing changes")
        void readerWrites(HttpMethod method, String path, Object body) {
            expectProblem(request(method, path, body, authorizationService.token("READER")), 403, ROLE_MISSING, path);

            assertThat(persons()).containsExactly("Jane");
        }

        @Test
        @DisplayName("an editor can add and delete")
        void editorWrites() {
            String token = authorizationService.token("EDITOR");

            request(HttpMethod.POST, PERSONS, PERSON, token).expectStatus().isCreated();
            request(HttpMethod.POST, RELATIONSHIPS, RELATIONSHIP, token).expectStatus().isCreated();
            jdbc.update("DELETE FROM relationships");
            request(HttpMethod.DELETE, JANE_SMITH, null, token).expectStatus().isNoContent();

            assertThat(persons()).containsExactly("John");
        }

        @Test
        @DisplayName("while the Authorization Service's keys can't be fetched, a request gets 503: the user can't help it")
        void keysAreUnavailable() {
            authorizationService.replacesItsKey();
            authorizationService.keysAnswer(aResponse().withStatus(500));

            expectProblem(request(HttpMethod.GET, SMITHS, null, authorizationService.token("READER")),
                    503, "The inner token can't be checked now", SMITHS);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/actuator/health", "/actuator/info"})
        @DisplayName("health and info, when exposed, need no inner token")
        void healthAndInfo(String path) {
            request(HttpMethod.GET, path, null, null).expectStatus().isOk();
        }

        @Test
        @DisplayName("everything else needs a role, also a path that doesn't exist")
        void everythingElse() {
            expectProblem(request(HttpMethod.GET, "/v3/api-docs", null, null), 401, INVALID_TOKEN, "/v3/api-docs");
            expectProblem(request(HttpMethod.GET, "/nothing", null, authorizationService.token()),
                    403, ROLE_MISSING, "/nothing");
        }
    }

    @Nested
    @TestPropertySource(properties = {"familyties.security.enabled=true", "spring.http.clients.ssl.bundle=family-ties"})
    @DisplayName("when it is on and the Authorization Service requires mutual TLS")
    class OverMutualTls {

        @DynamicPropertySource
        static void authorizationService(DynamicPropertyRegistry registry) {
            mutualTlsAuthorizationService.register(registry);
            bundle(registry, "family-ties", "client");
        }

        @BeforeEach
        void setUp() {
            mutualTlsAuthorizationService.publishesItsKey();
        }

        @Test
        @DisplayName("the microservice fetches the keys with the client certificate of spring.http.clients.ssl.bundle")
        void withClientCertificate() {
            request(HttpMethod.GET, SMITHS, null, mutualTlsAuthorizationService.token("READER")).expectStatus().isOk()
                    .expectBody().jsonPath("$[0].firstName").isEqualTo("Jane");
        }

        @Nested
        @DisplayName("without a client certificate")
        class WithoutClientCertificate {

            @DynamicPropertySource
            static void noCertificate(DynamicPropertyRegistry registry) {
                registry.add("spring.http.clients.ssl.bundle", () -> "no-certificate");
                bundle(registry, "no-certificate", null);
            }

            @Test
            @DisplayName("the microservice gets no keys, and a request gets 503")
            void withoutClientCertificate() {
                expectProblem(request(HttpMethod.GET, SMITHS, null, mutualTlsAuthorizationService.token("READER")),
                        503, "The inner token can't be checked now", SMITHS);
            }
        }
    }

    // A bundle that trusts the Authorization Service, with this key store or without one
    private static void bundle(DynamicPropertyRegistry registry, String name, String keyStore) {
        for (String property : certificates.bundle(name, keyStore, "trusts-server")) {
            String[] setting = property.split("=", 2);
            registry.add(setting[0], () -> setting[1]);
        }
    }

    @Nested
    @DisplayName("when it is off, as it is by default,")
    class Off {

        @Test
        @DisplayName("requests need no inner token")
        void withoutToken() {
            request(HttpMethod.POST, PERSONS, PERSON, null).expectStatus().isCreated();
            request(HttpMethod.POST, RELATIONSHIPS, RELATIONSHIP, null).expectStatus().isCreated();
            request(HttpMethod.GET, PARENTS, null, null).expectStatus().isOk();
            jdbc.update("DELETE FROM relationships");
            request(HttpMethod.DELETE, JANE_SMITH, null, null).expectStatus().isNoContent();
        }

        @Test
        @DisplayName("a token is ignored, and the answers have no headers of the security")
        void answersAreUnchanged() {
            request(HttpMethod.GET, SMITHS, null, "not-a-token").expectStatus().isOk()
                    .expectHeader().doesNotExist(HttpHeaders.WWW_AUTHENTICATE)
                    .expectHeader().doesNotExist(HttpHeaders.SET_COOKIE)
                    .expectHeader().doesNotExist("X-Frame-Options")
                    .expectHeader().doesNotExist(HttpHeaders.CACHE_CONTROL);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"jwk-set-uri", "issuer-uri", "audiences"})
    @DisplayName("the microservice refuses to start when security is on and it doesn't know how to check a token: no")
    void refusesToStart(String missing) {
        String prefix = "spring.security.oauth2.resourceserver.jwt.";
        String[] settings = Stream.of("jwk-set-uri=http://localhost:1/keys", "issuer-uri=https://authz.example.com",
                        "audiences=family-ties")
                .filter(setting -> !setting.startsWith(missing + "="))
                .map(setting -> "--" + prefix + setting)
                .toArray(String[]::new);

        assertThatThrownBy(() -> new SpringApplicationBuilder(FamilyTiesApplication.class)
                .properties("server.port=0", "familyties.security.enabled=true",
                        "spring.datasource.url=jdbc:h2:mem:refuses-to-start")
                .run(settings).close())
                .rootCause()
                .hasMessageContaining(prefix + missing)
                .hasMessageContaining("familyties.security.enabled=true");
    }

    static Stream<Arguments> everyOperation() {
        return Stream.concat(everyWrite(), Stream.of(
                arguments(HttpMethod.GET, SMITHS, null),
                arguments(HttpMethod.GET, PARENTS, null)));
    }

    static Stream<Arguments> everyWrite() {
        return Stream.of(
                arguments(HttpMethod.POST, PERSONS, PERSON),
                arguments(HttpMethod.DELETE, JANE_SMITH, null),
                arguments(HttpMethod.POST, RELATIONSHIPS, RELATIONSHIP));
    }

    // Suppliers, because the parameters are made before the stub has its key
    static Stream<Arguments> invalidTokens() {
        List<String> roles = List.of("EDITOR");
        return Stream.of(
                invalid("not a JWT", () -> "not-a-token"),
                invalid("signed by another", () -> authorizationService.tokenSignedByAnother("EDITOR")),
                invalid("expired", () -> authorizationService.token("at+jwt", claims -> claims
                        .claim("roles", roles).expirationTime(Date.from(Instant.now().minusSeconds(120))))),
                invalid("without an expiry", () -> authorizationService.token("at+jwt", claims -> claims
                        .claim("roles", roles).expirationTime(null))),
                invalid("from another issuer", () -> authorizationService.token("at+jwt", claims -> claims
                        .claim("roles", roles).issuer("https://elsewhere.example.com"))),
                invalid("meant for another service", () -> authorizationService.token("at+jwt", claims -> claims
                        .claim("roles", roles).audience("another-service"))),
                invalid("not an access token (RFC 9068), but an ID token for example", () -> authorizationService.token("JWT",
                        claims -> claims.claim("roles", roles))));
    }

    private static Arguments invalid(String description, Supplier<String> token) {
        return arguments(description, token);
    }

    private RestTestClient.ResponseSpec request(HttpMethod method, String path, Object body, String token) {
        RestTestClient.RequestBodySpec request = client.method(method).uri(path);
        if (token != null) {
            request.headers(headers -> headers.setBearerAuth(token));
        }
        return (body == null ? request : request.contentType(MediaType.APPLICATION_JSON).body(body)).exchange();
    }

    private static RestTestClient.ResponseSpec expectProblem(RestTestClient.ResponseSpec answer, int status,
                                                             String detail, String path) {
        ProblemDetail problem = answer.expectStatus().isEqualTo(status)
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody(ProblemDetail.class).returnResult().getResponseBody();
        assertThat(problem).isNotNull();
        assertThat(problem.getDetail()).isEqualTo(detail);
        assertThat(problem.getInstance()).hasToString(path.split("\\?")[0]);
        return answer;
    }

    private List<String> persons() {
        return jdbc.queryForList("SELECT first_name FROM persons", String.class);
    }
}
