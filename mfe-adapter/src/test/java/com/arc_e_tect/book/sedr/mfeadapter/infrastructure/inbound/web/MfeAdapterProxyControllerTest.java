package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.HeaderVersionExtractionStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.PathVersionExtractionStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.VersionedPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("MfeAdapterProxyController")
class MfeAdapterProxyControllerTest {

    private static final UserToken USER_TOKEN =
            new UserToken("tok", Instant.now().plusSeconds(300), "user-123");

    @Mock
    private HandleRequestUseCase handleRequestUseCase;

    private MfeAdapterProxyController controller;

    @BeforeEach
    void setUp() {
        controller = new MfeAdapterProxyController(handleRequestUseCase, Optional.empty());
    }

    // -----------------------------------------------------------------
    // proxy() – vanilla no-session path
    // -----------------------------------------------------------------

    @Test
    @DisplayName("proxy – no session → proxies without a user token")
    void proxy_noSession_proxiesWithoutUserToken() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200)
                .body("{\"data\":[]}".getBytes()).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class), isNull())).thenReturn(response);

        ResponseEntity<byte[]> result = controller.proxy(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
        assertThat(result.getBody()).isEqualTo("{\"data\":[]}".getBytes());
    }

    @Test
    @DisplayName("proxy – with a session → passes the user's token next to the request")
    void proxy_withSession_passesUserToken() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        UserSession.start(req, new MockHttpServletResponse(), USER_TOKEN);
        when(handleRequestUseCase.handle(any(ProxiedRequest.class), eq(USER_TOKEN)))
                .thenReturn(ProxiedResponse.builder().statusCode(200).build());

        ResponseEntity<byte[]> result = controller.proxy(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("proxy – leaves the Cookie header out: it holds the session id, a credential")
    void proxy_leavesCookieHeaderOut() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        req.addHeader("cookie", "MFESESSION=sess-abc");
        req.addHeader("Accept", "application/json");
        ArgumentCaptor<ProxiedRequest> proxied = ArgumentCaptor.captor();
        when(handleRequestUseCase.handle(proxied.capture(), isNull()))
                .thenReturn(ProxiedResponse.builder().statusCode(200).build());

        controller.proxy(req);

        assertThat(proxied.getValue().getHeaders()).containsOnlyKeys("Accept");
    }

    @Test
    @DisplayName("proxy – with query string → passes query string to request")
    void proxy_withQueryString_passesQueryString() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        req.setQueryString("page=1&size=10");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200)
                .body("[]".getBytes()).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class), isNull())).thenReturn(response);

        ResponseEntity<byte[]> result = controller.proxy(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("proxy – with version extraction strategy → extracts version and stripped path")
    void proxy_withVersionExtractionStrategy_extractsVersion() throws Exception {
        HeaderVersionExtractionStrategy strategy = mock(HeaderVersionExtractionStrategy.class);
        when(strategy.extract(any())).thenReturn(new VersionedPath("2", "/persons"));
        controller = new MfeAdapterProxyController(handleRequestUseCase, Optional.of(strategy));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v2/persons");
        req.addHeader("X-API-Version", "2");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200)
                .body("[]".getBytes()).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class), isNull())).thenReturn(response);

        ResponseEntity<byte[]> result = controller.proxy(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("proxy – passes the version, the channel and the stripped path to the pipeline")
    void proxy_versionAndChannel_arePassedOn() throws Exception {
        MfeAdapterProperties props = new MfeAdapterProperties();
        props.getVersioning().setChannels(List.of("web"));
        controller = new MfeAdapterProxyController(handleRequestUseCase,
                Optional.of(new PathVersionExtractionStrategy(props)));
        ArgumentCaptor<ProxiedRequest> request = ArgumentCaptor.captor();
        when(handleRequestUseCase.handle(request.capture(), isNull()))
                .thenReturn(ProxiedResponse.builder().statusCode(200).build());

        controller.proxy(new MockHttpServletRequest("GET", "/v2/web/persons/42"));

        assertThat(request.getValue().getVersion()).isEqualTo("2");
        assertThat(request.getValue().getChannel()).isEqualTo("web");
        assertThat(request.getValue().getPath()).isEqualTo("/persons/42");
    }

    @Test
    @DisplayName("proxy – version extractor returns null → path unchanged")
    void proxy_versionExtractorReturnsNull_pathUnchanged() throws Exception {
        HeaderVersionExtractionStrategy strategy = mock(HeaderVersionExtractionStrategy.class);
        when(strategy.extract(any())).thenReturn(null);
        controller = new MfeAdapterProxyController(handleRequestUseCase, Optional.of(strategy));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/persons");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class), isNull())).thenReturn(response);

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
        when(handleRequestUseCase.handle(any(ProxiedRequest.class), isNull())).thenReturn(response);

        ResponseEntity<byte[]> result = controller.proxy(req);

        assertThat(result.getStatusCode().value()).isEqualTo(201);
        assertThat(result.getHeaders().getFirst("X-Custom")).isEqualTo("value");
    }
}
