package com.arc_e_tect.mfa.framework.infrastructure.inbound.web;

import com.arc_e_tect.mfa.framework.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.mfa.framework.domain.model.ApiKeyScope;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.filter.GatewayTrustFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.ErrorResponseException;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("The operations an MFA exposes")
@ExtendWith(OutputCaptureExtension.class)
class ExposedOperationsTest {

    private static final String NOT_OFFERED = "The MFA does not offer this operation";
    private static final String SCOPE_DENIED = "The API key's scope does not allow this request";
    private static final String PREFIX = "mfe-adapter.exposed-operations.operations[0].";

    @Nested
    @DisplayName("with a list of operations")
    class Listed {

        private final ExposedOperations operations = ExposedOperations.of(config(
                operation("/v1/persons/{id}", Set.of(), HttpMethod.GET, HttpMethod.DELETE),
                operation("/v1/persons", Set.of(), HttpMethod.POST),
                operation("/v1/documents/**", Set.of(), HttpMethod.GET)), false, false);

        @Test
        @DisplayName("warns about nothing")
        void noWarning(CapturedOutput output) {
            ExposedOperations.of(config(operation("/v1/persons", Set.of(), HttpMethod.GET)), false, false);

            assertThat(output).doesNotContain("WARN");
        }

        @Test
        @DisplayName("lets a listed method and path through")
        void listed() {
            assertAllowed(operations, request("GET", "/v1/persons/42"));
            assertAllowed(operations, request("DELETE", "/v1/persons/42"));
            assertAllowed(operations, request("POST", "/v1/persons"));
        }

        @Test
        @DisplayName("matches the path without its query string")
        void queryString() {
            MockHttpServletRequest request = request("GET", "/v1/persons/42");
            request.setQueryString("expand=all");
            assertAllowed(operations, request);
        }

        @Test
        @DisplayName("matches a path variable with one segment, and ** with any number")
        void patterns() {
            assertNotOffered(operations, request("GET", "/v1/persons/42/addresses"));
            assertAllowed(operations, request("GET", "/v1/documents/2026/12/report"));
        }

        @Test
        @DisplayName("matches the path within the application, without its context path")
        void contextPath() {
            MockHttpServletRequest request = request("GET", "/mfa/v1/persons/42");
            request.setContextPath("/mfa");
            assertAllowed(operations, request);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/v1/secrets", "/v1/persons/42/", "/v1/person/42", "/"})
        @DisplayName("refuses a path that isn't listed with 404")
        void unlistedPath(String path) {
            assertNotOffered(operations, request("GET", path));
        }

        @ParameterizedTest
        @ValueSource(strings = {"PUT", "PATCH", "POST"})
        @DisplayName("refuses a method that isn't listed for the path with 404")
        void unlistedMethod(String method) {
            assertNotOffered(operations, request(method, "/v1/persons/42"));
        }
    }

    @Test
    @DisplayName("without a list, refuses every request with 404, and warns about it")
    void none(CapturedOutput output) {
        ExposedOperations operations = ExposedOperations.of(new MfeAdapterProperties.ExposedOperations(), false, false);

        assertNotOffered(operations, request("GET", "/v1/persons/42"));
        assertThat(output).contains("No operations under mfe-adapter.exposed-operations: every proxied request gets 404")
                .doesNotContain("pass-through=true");
    }

    @Test
    @DisplayName("with pass-through, lets every request through, and warns that it is never for production")
    void passThrough(CapturedOutput output) {
        MfeAdapterProperties.ExposedOperations config = new MfeAdapterProperties.ExposedOperations();
        config.setPassThrough(true);
        ExposedOperations operations = ExposedOperations.of(config, false, false);

        assertAllowed(operations, request("PUT", "/anything/at/all"));
        assertThat(output).contains("mfe-adapter.exposed-operations.pass-through=true: every request is forwarded "
                        + "to the microservice; a development aid, never for production")
                .doesNotContain("No operations");
    }

    @Nested
    @DisplayName("with an operation that requires scopes")
    class Scopes {

        private final ExposedOperations operations = ExposedOperations.of(config(
                operation("/v1/audit/**", Set.of(ApiKeyScope.AUDIT), HttpMethod.GET),
                operation("/v1/**", Set.of(), HttpMethod.GET)), true, false);

        @Test
        @DisplayName("lets a request through whose API key has one of them")
        void hasScope() {
            assertAllowed(operations, request("GET", "/v1/audit/log", ApiKeyScope.AUDIT));
        }

        @Test
        @DisplayName("refuses a request whose API key has another scope with 403")
        void otherScope() {
            assertScopeDenied(operations, request("GET", "/v1/audit/log", ApiKeyScope.WRITE));
        }

        @Test
        @DisplayName("refuses a request without a verified scope with 403")
        void noScope() {
            assertScopeDenied(operations, request("GET", "/v1/audit/log"));
        }

        @Test
        @DisplayName("applies the first operation that matches, in the order of the list")
        void firstMatch() {
            assertAllowed(operations, request("GET", "/v1/persons", ApiKeyScope.READ));
        }
    }

    @Nested
    @DisplayName("with the login on, reserves /auth and every path below it for the MFA's own endpoints")
    class LoginReservesAuth {

        private static final HttpMethod[] ALL = {HttpMethod.GET, HttpMethod.HEAD, HttpMethod.POST, HttpMethod.PUT,
                HttpMethod.PATCH, HttpMethod.DELETE, HttpMethod.OPTIONS};

        @ParameterizedTest
        @ValueSource(strings = {"/auth", "/auth/", "/auth/unknown", "/auth/session", "/auth/a/b/c", "/auth;v=1/x"})
        @DisplayName("refuses a request in /auth with 404, also with pass-through")
        void passThrough(String path) {
            MfeAdapterProperties.ExposedOperations config = new MfeAdapterProperties.ExposedOperations();
            config.setPassThrough(true);

            assertNotOffered(ExposedOperations.of(config, false, true), request("POST", path));
        }

        @ParameterizedTest
        @ValueSource(strings = {"/**", "/{first}/**"})
        @DisplayName("refuses a request in /auth with 404, also when an operation whose pattern starts with a wildcard matches it")
        void wildcard(String pattern) {
            ExposedOperations operations = ExposedOperations.of(config(operation(pattern, Set.of(), ALL)), false, true);

            assertNotOffered(operations, request("GET", "/auth/unknown"));
            assertAllowed(operations, request("GET", "/v1/persons"));
        }

        @Test
        @DisplayName("refuses a request in /auth with 404 within the application, without its context path")
        void contextPath() {
            MfeAdapterProperties.ExposedOperations config = new MfeAdapterProperties.ExposedOperations();
            config.setPassThrough(true);
            ExposedOperations operations = ExposedOperations.of(config, false, true);
            MockHttpServletRequest reserved = request("GET", "/mfa/auth/unknown");
            reserved.setContextPath("/mfa");
            MockHttpServletRequest ordinary = request("GET", "/auth/v1/persons");
            ordinary.setContextPath("/auth");

            assertNotOffered(operations, reserved);
            assertAllowed(operations, ordinary);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/authorization", "/authorization/42", "/auth-codes/42", "/v1/auth/42"})
        @DisplayName("compares whole path segments: forwards a path that only starts with the letters of auth")
        void wholeSegments(String path) {
            ExposedOperations operations = ExposedOperations.of(config(operation("/**", Set.of(), ALL)), false, true);

            assertAllowed(operations, request("GET", path));
        }

        @ParameterizedTest
        @ValueSource(strings = {"/auth", "/auth/", "/auth/unknown", "/auth/{id}", "/auth/**"})
        @DisplayName("refuses a configuration with an operation in /auth, naming its property")
        void refusesOperation(String path) {
            MfeAdapterProperties.ExposedOperations config = config(
                    operation("/v1/persons", Set.of(), HttpMethod.GET),
                    operation(path, Set.of(), HttpMethod.GET));

            assertThatThrownBy(() -> ExposedOperations.of(config, false, true))
                    .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                    .hasMessageContainingAll("mfe-adapter.exposed-operations.operations[1].path",
                            "/auth is reserved for the MFA's own endpoints while the login is on");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/authorization/**", "/auth-codes/{id}", "/v1/auth/**", "/**", "/{first}/**"})
        @DisplayName("accepts an operation outside /auth, or one whose pattern starts with a wildcard")
        void acceptsOperation(String path) {
            assertThatCode(() -> ExposedOperations.of(config(operation(path, Set.of(), HttpMethod.GET)), false, true))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("with the login off, treats /auth as an ordinary path")
    class LoginOff {

        @Test
        @DisplayName("accepts an operation in /auth, and forwards it")
        void operation() {
            ExposedOperations operations = ExposedOperations.of(
                    config(ExposedOperationsTest.operation("/auth/**", Set.of(), HttpMethod.GET)), false, false);

            assertAllowed(operations, request("GET", "/auth/unknown"));
        }

        @Test
        @DisplayName("forwards a request in /auth with pass-through")
        void passThrough() {
            MfeAdapterProperties.ExposedOperations config = new MfeAdapterProperties.ExposedOperations();
            config.setPassThrough(true);

            assertAllowed(ExposedOperations.of(config, false, false), request("POST", "/auth/session"));
        }
    }

    @Nested
    @DisplayName("refuses a configuration")
    class Refuses {

        @Test
        @DisplayName("with an operation without methods")
        void noMethods() {
            assertRefused(config(operation("/v1/persons", Set.of())), false, PREFIX + "methods");
        }

        @ParameterizedTest
        @ValueSource(strings = {"v1/persons", "/v1/{id", ""})
        @DisplayName("with a path that isn't a path pattern")
        void badPath(String path) {
            assertRefused(config(operation(path, Set.of(), HttpMethod.GET)), false, PREFIX + "path");
        }

        @Test
        @DisplayName("with scopes, when gateway trust is off: there is no verified scope")
        void scopesWithoutGatewayTrust() {
            assertRefused(config(operation("/v1/audit", Set.of(ApiKeyScope.AUDIT), HttpMethod.GET)), false,
                    PREFIX + "scopes", "mfe-adapter.security.gateway-trust.enabled=true");
        }
    }

    private static MfeAdapterProperties.ExposedOperations config(
            MfeAdapterProperties.ExposedOperations.Operation... operations) {
        MfeAdapterProperties.ExposedOperations config = new MfeAdapterProperties.ExposedOperations();
        config.setOperations(new ArrayList<>(List.of(operations)));
        return config;
    }

    private static MfeAdapterProperties.ExposedOperations.Operation operation(
            String path, Set<ApiKeyScope> scopes, HttpMethod... methods) {
        MfeAdapterProperties.ExposedOperations.Operation operation = new MfeAdapterProperties.ExposedOperations.Operation();
        operation.setMethods(Set.of(methods));
        operation.setPath(path);
        operation.setScopes(scopes);
        return operation;
    }

    private static MockHttpServletRequest request(String method, String path) {
        return new MockHttpServletRequest(method, path);
    }

    private static MockHttpServletRequest request(String method, String path, ApiKeyScope scope) {
        MockHttpServletRequest request = request(method, path);
        request.setAttribute(GatewayTrustFilter.SCOPE_ATTRIBUTE, scope);
        return request;
    }

    private static void assertAllowed(ExposedOperations operations, MockHttpServletRequest request) {
        assertThatCode(() -> operations.check(request)).doesNotThrowAnyException();
    }

    private static void assertNotOffered(ExposedOperations operations, MockHttpServletRequest request) {
        assertThatThrownBy(() -> operations.check(request))
                .isInstanceOfSatisfying(ErrorResponseException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(404);
                    assertThat(e.getBody().getDetail()).isEqualTo(NOT_OFFERED);
                });
    }

    private static void assertScopeDenied(ExposedOperations operations, MockHttpServletRequest request) {
        assertThatThrownBy(() -> operations.check(request))
                .isInstanceOfSatisfying(ErrorResponseException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(403);
                    assertThat(e.getBody().getDetail()).isEqualTo(SCOPE_DENIED);
                });
    }

    private static void assertRefused(MfeAdapterProperties.ExposedOperations config, boolean gatewayTrust,
                                      String... messageParts) {
        assertThatThrownBy(() -> ExposedOperations.of(config, gatewayTrust, false))
                .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                .hasMessageContainingAll(messageParts);
    }
}
