package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@DisplayName("GatewayTrustFilter")
class GatewayTrustFilterTest {

    // -----------------------------------------------------------------
    // The default verifier: the header check
    // -----------------------------------------------------------------

    @Nested
    @DisplayName("with the default HeaderGatewayTrustVerifier")
    class WithHeaderVerifier {

        private final MfeAdapterProperties properties = new MfeAdapterProperties();
        // Defaults: header = "X-API-Key-Validated", value = "true"
        private final GatewayTrustFilter filter =
                new GatewayTrustFilter(new HeaderGatewayTrustVerifier(properties), false);

        @Test
        @DisplayName("request with valid header → passes through filter chain")
        void doFilter_validHeader_passesThrough() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/items");
            request.addHeader("X-API-Key-Validated", "true");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, chain);

            verify(chain).doFilter(request, response);
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("request with valid header → scope attribute READ is set (no scope header)")
        void doFilter_validHeader_defaultScopeRead() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/items");
            request.addHeader("X-API-Key-Validated", "true");
            // no scope header → should default to READ
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, chain);

            assertThat(request.getAttribute(GatewayTrustFilter.SCOPE_ATTRIBUTE))
                    .isEqualTo(ApiKeyScope.READ);
        }

        @Test
        @DisplayName("request with valid header and WRITE scope → scope attribute WRITE is set")
        void doFilter_validHeader_writeScopeForwarded() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/items");
            request.addHeader("X-API-Key-Validated", "true");
            request.addHeader("X-API-Key-Scope", "WRITE");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, chain);

            assertThat(request.getAttribute(GatewayTrustFilter.SCOPE_ATTRIBUTE))
                    .isEqualTo(ApiKeyScope.WRITE);
        }

        @Test
        @DisplayName("request without validation header → 403 returned")
        void doFilter_missingHeader_returns403() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/items");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, chain);

            assertForbiddenProblem(response);
            verifyNoInteractions(chain);
        }

        @Test
        @DisplayName("request with header value 'false' → 403 returned")
        void doFilter_falseHeaderValue_returns403() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/items");
            request.addHeader("X-API-Key-Validated", "false");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, chain);

            assertForbiddenProblem(response);
            verifyNoInteractions(chain);
        }

        @Test
        @DisplayName("header value matching is case-insensitive")
        void doFilter_headerValueCaseInsensitive_passesThrough() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/items");
            request.addHeader("X-API-Key-Validated", "TRUE");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, chain);

            verify(chain).doFilter(request, response);
        }
    }

    // -----------------------------------------------------------------
    // An alternative verifier plugged in
    // -----------------------------------------------------------------

    @Nested
    @DisplayName("with an alternative GatewayTrustVerifier")
    class WithAlternativeVerifier {

        // Trusts only requests that carry the alternative's own proof
        private final GatewayTrustVerifier alternative = request ->
                "proof".equals(request.getHeader("X-Own-Proof"))
                        ? Optional.of(ApiKeyScope.AUDIT)
                        : Optional.empty();
        private final GatewayTrustFilter filter = new GatewayTrustFilter(alternative, false);

        @Test
        @DisplayName("the alternative's verdict decides: trusted → passes with the alternative's scope")
        void doFilter_trustedByAlternative_passesThrough() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/items");
            request.addHeader("X-Own-Proof", "proof");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, chain);

            verify(chain).doFilter(request, response);
            assertThat(request.getAttribute(GatewayTrustFilter.SCOPE_ATTRIBUTE))
                    .isEqualTo(ApiKeyScope.AUDIT);
        }

        @Test
        @DisplayName("the alternative's verdict decides: the default header alone → 403")
        void doFilter_onlyDefaultHeader_returns403() throws Exception {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/items");
            request.addHeader("X-API-Key-Validated", "true");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, chain);

            assertForbiddenProblem(response);
            verifyNoInteractions(chain);
        }
    }

    // -----------------------------------------------------------------
    // Exemptions
    // -----------------------------------------------------------------

    @Nested
    @DisplayName("shouldNotFilter exemptions, with login on")
    class ExemptionsWithLogin {

        private final GatewayTrustFilter filter = new GatewayTrustFilter(
                new HeaderGatewayTrustVerifier(new MfeAdapterProperties()), true);

        @Test
        @DisplayName("actuator health endpoint is exempt from verification")
        void shouldNotFilter_actuatorHealth_returnsTrue() {
            MockHttpServletRequest healthRequest = new MockHttpServletRequest("GET", "/actuator/health");
            assertThat(filter.shouldNotFilter(healthRequest)).isTrue();
        }

        @Test
        @DisplayName("actuator info endpoint is exempt from verification")
        void shouldNotFilter_actuatorInfo_returnsTrue() {
            MockHttpServletRequest infoRequest = new MockHttpServletRequest("GET", "/actuator/info");
            assertThat(filter.shouldNotFilter(infoRequest)).isTrue();
        }

        @Test
        @DisplayName("/auth/login is exempt – browser redirect carries no gateway proof")
        void shouldNotFilter_authLogin_returnsTrue() {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/auth/login");
            assertThat(filter.shouldNotFilter(request)).isTrue();
        }

        @Test
        @DisplayName("/auth/callback is exempt – IdP redirect carries no gateway proof")
        void shouldNotFilter_authCallback_returnsTrue() {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/auth/callback");
            assertThat(filter.shouldNotFilter(request)).isTrue();
        }

        @Test
        @DisplayName("/auth/logout is exempt – browser navigation carries no gateway proof")
        void shouldNotFilter_authLogout_returnsTrue() {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/auth/logout");
            assertThat(filter.shouldNotFilter(request)).isTrue();
        }

        @Test
        @DisplayName("API endpoint is NOT exempt from verification")
        void shouldNotFilter_apiEndpoint_returnsFalse() {
            MockHttpServletRequest apiRequest = new MockHttpServletRequest("GET", "/api/customers");
            assertThat(filter.shouldNotFilter(apiRequest)).isFalse();
        }
    }

    @Nested
    @DisplayName("shouldNotFilter exemptions, with login off")
    class ExemptionsWithoutLogin {

        private final GatewayTrustFilter filter = new GatewayTrustFilter(
                new HeaderGatewayTrustVerifier(new MfeAdapterProperties()), false);

        @Test
        @DisplayName("actuator health endpoint is still exempt from verification")
        void shouldNotFilter_actuatorHealth_returnsTrue() {
            MockHttpServletRequest healthRequest = new MockHttpServletRequest("GET", "/actuator/health");
            assertThat(filter.shouldNotFilter(healthRequest)).isTrue();
        }

        @Test
        @DisplayName("/auth/login is NOT exempt – without login it is an ordinary path to the microservice")
        void shouldNotFilter_authLogin_returnsFalse() {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/auth/login");
            assertThat(filter.shouldNotFilter(request)).isFalse();
        }
    }

    // The 403 answer is RFC 9457 problem details
    private static void assertForbiddenProblem(MockHttpServletResponse response) throws Exception {
        assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_FORBIDDEN);
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        JsonNode problem = JsonMapper.shared().readTree(response.getContentAsString());
        assertThat(problem.has("type")).isFalse(); // about:blank (RFC 9457 §3.1.1)
        assertThat(problem.path("title").asString()).isEqualTo("Forbidden");
        assertThat(problem.path("status").asInt()).isEqualTo(403);
        assertThat(problem.path("detail").asString()).isEqualTo("API key validation required");
        assertThat(problem.path("instance").asString()).isEqualTo("/api/items");
    }
}
