package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.HeaderVersionExtractionStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.VersionedPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("MfeAdapterProxyController")
class MfeAdapterProxyControllerTest {

    @Mock
    private HandleRequestUseCase handleRequestUseCase;

    private MfeAdapterProperties props;
    private MfeAdapterProxyController controller;

    @BeforeEach
    void setUp() {
        props = new MfeAdapterProperties();
        // session not required (vanilla)
        props.getSession().setRequired(false);
        controller = new MfeAdapterProxyController(handleRequestUseCase, props, Optional.empty());
    }

    // -----------------------------------------------------------------
    // proxy() – vanilla no-session path
    // -----------------------------------------------------------------

    @Test
    @DisplayName("proxy – no session cookie + session.required=false → uses anonymous sessionId")
    void proxy_noSessionCookie_sessionNotRequired_proxiesWithAnonymous() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200)
                .body("{\"data\":[]}".getBytes()).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class))).thenReturn(response);

        ResponseEntity<byte[]> result = controller.proxy(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
        assertThat(result.getBody()).isEqualTo("{\"data\":[]}".getBytes());
    }

    @Test
    @DisplayName("proxy – no session cookie + session.required=true → AuthenticationException, answered as 401")
    void proxy_noSessionCookie_sessionRequired_throwsAuthenticationException() {
        props.getSession().setRequired(true);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");

        assertThatThrownBy(() -> controller.proxy(req))
                .isInstanceOf(AuthenticationException.class)
                .hasMessage("No session cookie");
    }

    @Test
    @DisplayName("proxy – valid session cookie + session.required=true → proxies request")
    void proxy_validSessionCookie_sessionRequired_proxiesRequest() throws Exception {
        props.getSession().setRequired(true);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        req.setCookies(new Cookie("MFESESSION", "sess-abc"));
        req.addHeader("Accept", "application/json");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200)
                .body("[]".getBytes()).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class))).thenReturn(response);

        ResponseEntity<byte[]> result = controller.proxy(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("proxy – with query string → passes query string to request")
    void proxy_withQueryString_passesQueryString() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        req.setQueryString("page=1&size=10");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200)
                .body("[]".getBytes()).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class))).thenReturn(response);

        ResponseEntity<byte[]> result = controller.proxy(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("proxy – with version extraction strategy → extracts version and stripped path")
    void proxy_withVersionExtractionStrategy_extractsVersion() throws Exception {
        HeaderVersionExtractionStrategy strategy = mock(HeaderVersionExtractionStrategy.class);
        when(strategy.extract(any())).thenReturn(new VersionedPath("2", "/persons"));
        controller = new MfeAdapterProxyController(handleRequestUseCase, props, Optional.of(strategy));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v2/persons");
        req.addHeader("X-API-Version", "2");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200)
                .body("[]".getBytes()).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class))).thenReturn(response);

        ResponseEntity<byte[]> result = controller.proxy(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("proxy – version extractor returns null → path unchanged")
    void proxy_versionExtractorReturnsNull_pathUnchanged() throws Exception {
        HeaderVersionExtractionStrategy strategy = mock(HeaderVersionExtractionStrategy.class);
        when(strategy.extract(any())).thenReturn(null);
        controller = new MfeAdapterProxyController(handleRequestUseCase, props, Optional.of(strategy));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/persons");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class))).thenReturn(response);

        ResponseEntity<byte[]> result = controller.proxy(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("proxy – response has custom headers → they are propagated")
    void proxy_responseHeaders_arePropagated() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(201)
                .headers(java.util.Map.of("X-Custom", List.of("value")))
                .body(new byte[0])
                .build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class))).thenReturn(response);

        ResponseEntity<byte[]> result = controller.proxy(req);

        assertThat(result.getStatusCode().value()).isEqualTo(201);
        assertThat(result.getHeaders().getFirst("X-Custom")).isEqualTo("value");
    }
}
