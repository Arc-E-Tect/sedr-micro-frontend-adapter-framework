package com.arc_e_tect.mfa.framework.infrastructure.inbound.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("The path of a request within the application")
class RequestPathsTest {

    @ParameterizedTest(name = "context path ''{0}'', request URI {1} → {2}")
    @CsvSource({
            "'',    /v1/items,              /v1/items",
            "/mfa,  /mfa/v1/items,          /v1/items",
            "/mfa,  /mfa/,                  /",
            "/a/b,  /a/b/v1/items,          /v1/items",
            "/mfa,  /mfa/v1/a%20b;x=1/c,    /v1/a%20b;x=1/c",
            "/mfa,  /mfa/mfa/v1/items,      /mfa/v1/items"})
    @DisplayName("is the request URI without the servlet context path, raw: encoded, with its matrix parameters")
    void withinApplication(String contextPath, String requestUri, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", requestUri);
        request.setContextPath(contextPath);
        request.setQueryString("page=1");

        assertThat(RequestPaths.pathWithinApplication(request)).isEqualTo(path);
    }
}
