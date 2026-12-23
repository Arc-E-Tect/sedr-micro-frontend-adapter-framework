package com.arc_e_tect.mfa.framework.infrastructure.inbound.web;

import com.arc_e_tect.mfa.framework.domain.model.ProxiedRequest;
import com.arc_e_tect.mfa.framework.domain.model.ProxiedResponse;
import com.arc_e_tect.mfa.framework.domain.model.UserToken;
import com.arc_e_tect.mfa.framework.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.mfa.framework.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.mfa.framework.infrastructure.headers.HeaderPolicy;
import com.arc_e_tect.mfa.framework.domain.model.ApiKeyScope;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.filter.GatewayTrustFilter;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.strategy.HeaderVersionExtractionStrategy;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.strategy.PathVersionExtractionStrategy;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.strategy.VersionedPath;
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
@DisplayName("MfeAdapterProxy")
class MfeAdapterProxyTest {

    private static final UserToken USER_TOKEN =
            new UserToken("tok", Instant.now().plusSeconds(300), "user-123");

    @Mock
    private HandleRequestUseCase handleRequestUseCase;

    private final HeaderPolicy headerPolicy = new HeaderPolicy(new MfeAdapterProperties());

    private MfeAdapterProxy proxy;

    @BeforeEach
    void setUp() {
        proxy = new MfeAdapterProxy(handleRequestUseCase, Optional.empty(), headerPolicy);
    }

    // -----------------------------------------------------------------
    // proxy() – vanilla no-session path
    // -----------------------------------------------------------------

    @Test
    @DisplayName("forward – no session → proxies without a user token")
    void forward_noSession_proxiesWithoutUserToken() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200)
                .body("{\"data\":[]}".getBytes()).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class), isNull())).thenReturn(response);

        ResponseEntity<byte[]> result = proxy.forward(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
        assertThat(result.getBody()).isEqualTo("{\"data\":[]}".getBytes());
    }

    @Test
    @DisplayName("forward – with a session → passes the user's token next to the request")
    void forward_withSession_passesUserToken() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        UserSession.start(req, new MockHttpServletResponse(), USER_TOKEN);
        when(handleRequestUseCase.handle(any(ProxiedRequest.class), eq(USER_TOKEN)))
                .thenReturn(ProxiedResponse.builder().statusCode(200).build());

        ResponseEntity<byte[]> result = proxy.forward(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("forward – passes on only the headers the header policy allows, and the MFA's own Forwarded")
    void forward_passesOnlyAllowedHeaders() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        req.addHeader("cookie", "MFESESSION=sess-abc");
        req.addHeader("Accept", "application/json");
        req.addHeader("X-Custom", "value");
        req.addHeader("X-Forwarded-For", "203.0.113.1");
        ArgumentCaptor<ProxiedRequest> proxied = ArgumentCaptor.captor();
        when(handleRequestUseCase.handle(proxied.capture(), isNull()))
                .thenReturn(ProxiedResponse.builder().statusCode(200).build());

        proxy.forward(req);

        assertThat(proxied.getValue().getHeaders()).containsOnlyKeys("Accept", "Forwarded");
        assertThat(proxied.getValue().getHeaders().get("accept")).containsExactly("application/json");
    }

    @Test
    @DisplayName("forward – passes the API-key scope that gateway trust verified")
    void forward_passesVerifiedScope() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        req.setAttribute(GatewayTrustFilter.SCOPE_ATTRIBUTE, ApiKeyScope.READ);
        ArgumentCaptor<ProxiedRequest> proxied = ArgumentCaptor.captor();
        when(handleRequestUseCase.handle(proxied.capture(), isNull()))
                .thenReturn(ProxiedResponse.builder().statusCode(200).build());

        proxy.forward(req);

        assertThat(proxied.getValue().getApiKeyScope()).isEqualTo(ApiKeyScope.READ);
    }

    @Test
    @DisplayName("forward – with query string → passes query string to request")
    void forward_withQueryString_passesQueryString() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        req.setQueryString("page=1&size=10");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200)
                .body("[]".getBytes()).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class), isNull())).thenReturn(response);

        ResponseEntity<byte[]> result = proxy.forward(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("forward – with version extraction strategy → extracts version and stripped path")
    void forward_withVersionExtractionStrategy_extractsVersion() throws Exception {
        HeaderVersionExtractionStrategy strategy = mock(HeaderVersionExtractionStrategy.class);
        when(strategy.extract(any())).thenReturn(new VersionedPath("2", "/persons"));
        proxy = new MfeAdapterProxy(handleRequestUseCase, Optional.of(strategy), headerPolicy);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v2/persons");
        req.addHeader("X-API-Version", "2");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200)
                .body("[]".getBytes()).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class), isNull())).thenReturn(response);

        ResponseEntity<byte[]> result = proxy.forward(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("forward – passes the version, the channel and the stripped path to the pipeline")
    void forward_versionAndChannel_arePassedOn() throws Exception {
        MfeAdapterProperties props = new MfeAdapterProperties();
        props.getVersioning().setChannels(List.of("web"));
        proxy = new MfeAdapterProxy(handleRequestUseCase,
                Optional.of(new PathVersionExtractionStrategy(props)), headerPolicy);
        ArgumentCaptor<ProxiedRequest> request = ArgumentCaptor.captor();
        when(handleRequestUseCase.handle(request.capture(), isNull()))
                .thenReturn(ProxiedResponse.builder().statusCode(200).build());

        proxy.forward(new MockHttpServletRequest("GET", "/v2/web/persons/42"));

        assertThat(request.getValue().getVersion()).isEqualTo("2");
        assertThat(request.getValue().getChannel()).isEqualTo("web");
        assertThat(request.getValue().getPath()).isEqualTo("/persons/42");
    }

    @Test
    @DisplayName("forward – under a servlet context path, without version extraction → forwards the path within the application, with its query string")
    void forward_contextPath_forwardsPathWithinApplication() throws Exception {
        ArgumentCaptor<ProxiedRequest> request = ArgumentCaptor.captor();
        when(handleRequestUseCase.handle(request.capture(), isNull()))
                .thenReturn(ProxiedResponse.builder().statusCode(200).build());

        proxy.forward(underContextPath("/mfa/v1/items"));

        assertThat(request.getValue().getPath()).isEqualTo("/v1/items");
        assertThat(request.getValue().getQueryString()).isEqualTo("page=1");
        assertThat(request.getValue().getVersion()).isNull();
    }

    @Test
    @DisplayName("forward – under a servlet context path, with path versioning → reads the version and forwards the rest of the path")
    void forward_contextPath_pathVersioning() throws Exception {
        proxy = new MfeAdapterProxy(handleRequestUseCase,
                Optional.of(new PathVersionExtractionStrategy(new MfeAdapterProperties())), headerPolicy);
        ArgumentCaptor<ProxiedRequest> request = ArgumentCaptor.captor();
        when(handleRequestUseCase.handle(request.capture(), isNull()))
                .thenReturn(ProxiedResponse.builder().statusCode(200).build());

        proxy.forward(underContextPath("/mfa/v1/items"));

        assertThat(request.getValue().getVersion()).isEqualTo("1");
        assertThat(request.getValue().getPath()).isEqualTo("/items");
        assertThat(request.getValue().getQueryString()).isEqualTo("page=1");
    }

    @Test
    @DisplayName("forward – under a servlet context path, with header versioning → forwards the path within the application")
    void forward_contextPath_headerVersioning() throws Exception {
        proxy = new MfeAdapterProxy(handleRequestUseCase,
                Optional.of(new HeaderVersionExtractionStrategy(new MfeAdapterProperties())), headerPolicy);
        ArgumentCaptor<ProxiedRequest> request = ArgumentCaptor.captor();
        when(handleRequestUseCase.handle(request.capture(), isNull()))
                .thenReturn(ProxiedResponse.builder().statusCode(200).build());
        MockHttpServletRequest req = underContextPath("/mfa/v1/items");
        req.addHeader("X-API-Version", "1");

        proxy.forward(req);

        assertThat(request.getValue().getVersion()).isEqualTo("1");
        assertThat(request.getValue().getPath()).isEqualTo("/v1/items");
    }

    private static MockHttpServletRequest underContextPath(String requestUri) {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", requestUri);
        req.setContextPath("/mfa");
        req.setQueryString("page=1");
        return req;
    }

    @Test
    @DisplayName("forward – version extractor returns null → path unchanged")
    void forward_versionExtractorReturnsNull_pathUnchanged() throws Exception {
        HeaderVersionExtractionStrategy strategy = mock(HeaderVersionExtractionStrategy.class);
        when(strategy.extract(any())).thenReturn(null);
        proxy = new MfeAdapterProxy(handleRequestUseCase, Optional.of(strategy), headerPolicy);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/persons");
        ProxiedResponse response = ProxiedResponse.builder().statusCode(200).build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class), isNull())).thenReturn(response);

        ResponseEntity<byte[]> result = proxy.forward(req);

        assertThat(result.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("forward – the pipeline's response headers, which the header policy checked and the MFA's own code may add to, are propagated")
    void forward_responseHeaders_arePropagated() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(201)
                .headers(java.util.Map.of("X-Custom", List.of("value")))
                .body(new byte[0])
                .build();
        when(handleRequestUseCase.handle(any(ProxiedRequest.class), isNull())).thenReturn(response);

        ResponseEntity<byte[]> result = proxy.forward(req);

        assertThat(result.getStatusCode().value()).isEqualTo(201);
        assertThat(result.getHeaders().getFirst("X-Custom")).isEqualTo("value");
    }
}
