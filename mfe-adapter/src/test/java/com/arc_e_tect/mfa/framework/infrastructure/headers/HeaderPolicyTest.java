package com.arc_e_tect.mfa.framework.infrastructure.headers;

import com.arc_e_tect.mfa.framework.infrastructure.config.MfeAdapterProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("HeaderPolicy")
class HeaderPolicyTest {

    private MfeAdapterProperties props;

    @BeforeEach
    void setUp() {
        props = new MfeAdapterProperties();
    }

    private MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1/persons");
        request.setRemoteAddr("192.0.2.43");
        request.setScheme("https");
        request.setServerName("mfa.example.com");
        request.setServerPort(443);
        return request;
    }

    @Nested
    @DisplayName("the MFE's request headers")
    class FromMfe {

        @Test
        @DisplayName("the allowed headers cross, whatever the client's spelling of their names")
        void allowedHeadersCross() {
            MockHttpServletRequest request = request();
            request.addHeader("accept", "application/json");
            request.addHeader("ACCEPT-LANGUAGE", "nl");
            request.addHeader("Content-Type", "application/json");
            request.addHeader("Content-Language", "nl");
            request.addHeader("If-Match", "\"1\"");
            request.addHeader("If-None-Match", "\"2\"");
            request.addHeader("If-Modified-Since", "Mon, 21 Dec 2026 10:00:00 GMT");
            request.addHeader("If-Unmodified-Since", "Mon, 21 Dec 2026 10:00:00 GMT");
            request.addHeader("If-Range", "\"3\"");
            request.addHeader("Range", "bytes=0-99");
            request.addHeader("traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01");
            request.addHeader("tracestate", "vendor=value");

            Map<String, List<String>> headers = new HeaderPolicy(props).fromMfe(request);

            assertThat(headers.keySet()).containsExactlyInAnyOrder("accept", "ACCEPT-LANGUAGE", "Content-Type",
                    "Content-Language", "If-Match", "If-None-Match", "If-Modified-Since", "If-Unmodified-Since",
                    "If-Range", "Range", "traceparent", "tracestate", "Forwarded");
            assertThat(headers.get("Accept")).containsExactly("application/json");
        }

        @Test
        @DisplayName("a header the list doesn't name doesn't cross")
        void otherHeadersDontCross() {
            MockHttpServletRequest request = request();
            request.addHeader("X-Custom", "value");

            assertThat(new HeaderPolicy(props).fromMfe(request)).doesNotContainKey("X-Custom");
        }

        @Test
        @DisplayName("a header the MFA's configuration allows crosses too")
        void configuredHeadersCross() {
            props.getHeaders().getRequest().setAllowed(List.of("X-Correlation-Id"));
            MockHttpServletRequest request = request();
            request.addHeader("x-correlation-id", "abc");

            assertThat(new HeaderPolicy(props).fromMfe(request)).containsEntry("X-Correlation-Id", List.of("abc"));
        }

        @Test
        @DisplayName("a header that Connection names doesn't cross, default-allowed or configured, and neither does Connection (RFC 9110, section 7.6.1)")
        void connectionNominatedDontCross() {
            props.getHeaders().getRequest().setAllowed(List.of("X-Correlation-Id"));
            MockHttpServletRequest request = request();
            request.addHeader("Connection", "Accept, X-Correlation-Id");
            request.addHeader("Accept", "application/json");
            request.addHeader("X-Correlation-Id", "abc");
            request.addHeader("Content-Type", "application/json");

            assertThat(new HeaderPolicy(props).fromMfe(request).keySet())
                    .containsExactlyInAnyOrder("Content-Type", "Forwarded");
        }

        @Test
        @DisplayName("Connection names headers case-insensitively, over every Connection line, ignoring spaces and empty elements")
        void connectionListSyntax() {
            MockHttpServletRequest request = request();
            request.addHeader("connection", "  , aCcEpT-lAnGuAgE ,, ");
            request.addHeader("CONNECTION", "keep-alive,IF-MATCH");
            request.addHeader("Accept-Language", "nl");
            request.addHeader("If-Match", "\"1\"");
            request.addHeader("Range", "bytes=0-99");

            assertThat(new HeaderPolicy(props).fromMfe(request).keySet())
                    .containsExactlyInAnyOrder("Range", "Forwarded");
        }

        @Test
        @DisplayName("Connection: close removes no other header")
        void connectionClose() {
            MockHttpServletRequest request = request();
            request.addHeader("Connection", "close");
            request.addHeader("Accept", "application/json");

            assertThat(new HeaderPolicy(props).fromMfe(request)).containsEntry("Accept", List.of("application/json"));
        }

        @Test
        @DisplayName("Connection can't remove the Forwarded that the MFA sets itself")
        void connectionKeepsOwnForwarded() {
            MockHttpServletRequest request = request();
            request.addHeader("Connection", "Forwarded");

            assertThat(new HeaderPolicy(props).fromMfe(request))
                    .containsEntry("Forwarded", List.of("for=192.0.2.43;host=mfa.example.com;proto=https"));
        }

        @Test
        @DisplayName("the configured version header crosses, as it did before the policy")
        void versionHeaderCrosses() {
            props.getVersioning().setVersionHeader("X-Api-Version");
            MockHttpServletRequest request = request();
            request.addHeader("X-Api-Version", "2");

            assertThat(new HeaderPolicy(props).fromMfe(request)).containsEntry("X-Api-Version", List.of("2"));
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"Cookie", "Authorization", "Proxy-Authorization", "X-XSRF-TOKEN", "Host", "Content-Length",
                "Connection", "Keep-Alive", "TE", "Trailer", "Transfer-Encoding", "Upgrade",
                "Forwarded", "X-Forwarded-For", "X-Forwarded-Host", "X-Forwarded-Proto", "X-Forwarded-Port",
                "X-API-Key-Validated", "X-API-Key-Scope"})
        @DisplayName("what must never cross doesn't, even when the configuration allows it")
        void forbiddenHeadersNeverCross(String name) {
            MockHttpServletRequest request = request();
            request.addHeader(name, "from the client");

            assertThat(new HeaderPolicy(props).fromMfe(request).getOrDefault(name, List.of())).as(name)
                    .doesNotContain("from the client");
        }

        @Test
        @DisplayName("the gateway's headers don't cross under the names the MFA configured for them")
        void configuredGatewayHeadersDontCross() {
            props.getApiGateway().setValidatedHeader("X-Gateway-Checked");
            props.getApiGateway().setScopeHeader("X-Gateway-Scope");
            MockHttpServletRequest request = request();
            request.addHeader("x-gateway-checked", "true");
            request.addHeader("X-GATEWAY-SCOPE", "WRITE");

            Map<String, List<String>> headers = new HeaderPolicy(props).fromMfe(request);

            assertThat(headers).doesNotContainKeys("X-Gateway-Checked", "X-Gateway-Scope");
        }

        @Test
        @DisplayName("the MFA sets Forwarded itself, from the address, host and scheme of the request (RFC 7239)")
        void forwardedIsTheMfas() {
            MockHttpServletRequest request = request();
            request.addHeader("Forwarded", "for=203.0.113.1;host=evil.example;proto=http");
            request.addHeader("X-Forwarded-For", "203.0.113.1");

            Map<String, List<String>> headers = new HeaderPolicy(props).fromMfe(request);

            assertThat(headers.get("forwarded")).containsExactly("for=192.0.2.43;host=mfa.example.com;proto=https");
            assertThat(headers).doesNotContainKey("X-Forwarded-For");
        }

        @Test
        @DisplayName("Forwarded quotes what isn't a token: an IPv6 address in brackets, and a host with its port")
        void forwardedQuotes() {
            MockHttpServletRequest request = request();
            request.setRemoteAddr("2001:db8:cafe::17");
            request.setServerPort(8443);

            assertThat(new HeaderPolicy(props).fromMfe(request).get("Forwarded"))
                    .containsExactly("for=\"[2001:db8:cafe::17]\";host=\"mfa.example.com:8443\";proto=https");
        }

        @ParameterizedTest(name = "{0}://{1}:{2} from ''{3}''")
        @CsvSource(delimiter = '|', quoteCharacter = '\'', value = {
                "http  | az.AZ-09        | 80   | ::1        | for=\"[::1]\";host=az.AZ-09;proto=http",
                "http  | mfa.example.com | 443  | 192.0.2.43 | for=192.0.2.43;host=\"mfa.example.com:443\";proto=http",
                "https | mfa.example.com | 80   | 192.0.2.43 | for=192.0.2.43;host=\"mfa.example.com:80\";proto=https",
                "https | mfa.example.com | 0    | 192.0.2.43 | for=192.0.2.43;host=mfa.example.com;proto=https",
                "https | mfa.example.com | 443  | ''         | for=unknown;host=mfa.example.com;proto=https"})
        @DisplayName("Forwarded names the port only when it isn't the scheme's own, keeps a token as it is, and says unknown for a missing address")
        void forwardedValues(String scheme, String host, int port, String remoteAddr, String expected) {
            MockHttpServletRequest request = request();
            request.setScheme(scheme);
            request.setServerName(host);
            request.setServerPort(port);
            request.setRemoteAddr(remoteAddr);

            assertThat(new HeaderPolicy(props).fromMfe(request).get("Forwarded")).containsExactly(expected);
        }

        @Test
        @DisplayName("the headers that cross are looked up whatever the spelling, and can't be changed")
        void caseInsensitiveAndUnmodifiable() {
            MockHttpServletRequest request = request();
            request.addHeader("Accept", "application/json");

            Map<String, List<String>> headers = new HeaderPolicy(props).fromMfe(request);

            assertThat(headers.get("ACCEPT")).containsExactly("application/json");
            assertThatThrownBy(() -> headers.put("X-Custom", List.of("value"))).isInstanceOf(UnsupportedOperationException.class);
        }
    }

    @Nested
    @DisplayName("the microservice's response headers")
    class FromMicroservice {

        private Map<String, List<String>> microservice(String... namesAndValues) {
            Map<String, List<String>> headers = new LinkedHashMap<>();
            for (int i = 0; i < namesAndValues.length; i += 2) {
                headers.put(namesAndValues[i], List.of(namesAndValues[i + 1]));
            }
            return headers;
        }

        @Test
        @DisplayName("the allowed headers cross, whatever the microservice's spelling of their names")
        void allowedHeadersCross() {
            Map<String, List<String>> headers = new HeaderPolicy(props).fromMicroservice(microservice(
                    "content-type", "application/json",
                    "Content-Language", "nl",
                    "Content-Disposition", "attachment",
                    "Cache-Control", "no-store",
                    "ETag", "\"1\"",
                    "Last-Modified", "Mon, 21 Dec 2026 10:00:00 GMT",
                    "Expires", "Mon, 21 Dec 2026 11:00:00 GMT",
                    "Location", "/v1/persons/1",
                    "Retry-After", "120",
                    "Vary", "Accept",
                    "Content-Range", "bytes 0-99/1000",
                    "Accept-Ranges", "bytes"));

            assertThat(headers).hasSize(12);
            assertThat(headers.get("Content-Type")).containsExactly("application/json");
        }

        @Test
        @DisplayName("a header the list doesn't name doesn't cross")
        void otherHeadersDontCross() {
            assertThat(new HeaderPolicy(props).fromMicroservice(microservice("X-Internal-Node", "ms-3")))
                    .doesNotContainKey("X-Internal-Node");
        }

        @Test
        @DisplayName("a header that Connection names doesn't cross, default-allowed or configured, and neither does Connection (RFC 9110, section 7.6.1)")
        void connectionNominatedDontCross() {
            props.getHeaders().getResponse().setAllowed(List.of("X-Total-Count"));

            Map<String, List<String>> headers = new HeaderPolicy(props).fromMicroservice(microservice(
                    "connection", "ETag, x-total-count",
                    "ETag", "\"1\"",
                    "X-Total-Count", "42",
                    "Content-Type", "application/json"));

            assertThat(headers.keySet()).containsExactly("Content-Type");
        }

        @Test
        @DisplayName("Connection names headers case-insensitively, under every spelling of its name, ignoring spaces and empty elements")
        void connectionListSyntax() {
            // Case-sensitive, as the map the microservice's response comes in may be
            Map<String, List<String>> response = new LinkedHashMap<>();
            response.put("Connection", List.of("etag"));
            response.put("CONNECTION", List.of(" , Cache-Control,,", "LAST-modified"));
            response.put("ETag", List.of("\"1\""));
            response.put("Cache-Control", List.of("no-store"));
            response.put("Last-Modified", List.of("Mon, 21 Dec 2026 10:00:00 GMT"));
            response.put("Vary", List.of("Accept"));

            assertThat(new HeaderPolicy(props).fromMicroservice(response).keySet()).containsExactly("Vary");
        }

        @Test
        @DisplayName("Connection: close, or a Connection without values, removes no other header")
        void connectionClose() {
            Map<String, List<String>> response = new LinkedHashMap<>();
            response.put("Connection", null);
            response.put("connection", List.of("close"));
            response.put("ETag", List.of("\"1\""));

            assertThat(new HeaderPolicy(props).fromMicroservice(response)).containsEntry("ETag", List.of("\"1\""));
        }

        @Test
        @DisplayName("a header the MFA's configuration allows crosses too")
        void configuredHeadersCross() {
            props.getHeaders().getResponse().setAllowed(List.of("X-Total-Count"));

            assertThat(new HeaderPolicy(props).fromMicroservice(microservice("x-total-count", "42")))
                    .containsEntry("X-Total-Count", List.of("42"));
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"Set-Cookie", "Set-Cookie2", "Content-Length", "Transfer-Encoding", "Connection",
                "Keep-Alive", "TE", "Trailer", "Upgrade", "Proxy-Authenticate"})
        @DisplayName("what must never cross doesn't: the microservice can't set a cookie on the MFA's origin")
        void forbiddenHeadersNeverCross(String name) {
            assertThat(new HeaderPolicy(props).fromMicroservice(microservice(name, "from the microservice")))
                    .doesNotContainKey(name);
        }

        @Test
        @DisplayName("the headers that cross are looked up whatever the spelling, and can't be changed")
        void caseInsensitiveAndUnmodifiable() {
            Map<String, List<String>> headers = new HeaderPolicy(props).fromMicroservice(microservice("ETag", "\"1\""));

            assertThat(headers.get("etag")).containsExactly("\"1\"");
            assertThatThrownBy(() -> headers.remove("ETag")).isInstanceOf(UnsupportedOperationException.class);
        }
    }

    @Nested
    @DisplayName("the configuration")
    class Configuration {

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"cookie", "Authorization", "Forwarded", "X-Forwarded-For", "Host", "X-API-Key-Validated"})
        @DisplayName("allowing a request header that must never cross stops the MFA from starting")
        void forbiddenRequestHeader(String name) {
            props.getHeaders().getRequest().setAllowed(List.of(name));

            assertThatThrownBy(() -> new HeaderPolicy(props))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("mfe-adapter.headers.request.allowed")
                    .hasMessageContaining(name);
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"set-cookie", "Transfer-Encoding"})
        @DisplayName("allowing a response header that must never cross stops the MFA from starting")
        void forbiddenResponseHeader(String name) {
            props.getHeaders().getResponse().setAllowed(List.of(name));

            assertThatThrownBy(() -> new HeaderPolicy(props))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("mfe-adapter.headers.response.allowed")
                    .hasMessageContaining(name);
        }
    }
}
