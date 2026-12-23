package com.arc_e_tect.mfa.examples.security;

import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.tomcat.autoconfigure.TomcatServerProperties;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.filter.ForwardedHeaderFilter;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The mtls profile, which Docker Compose runs behind the API gateway (#159).
 *
 * <p>The profile can't start here: it needs the example's certificates. The test reads the profile's settings instead,
 * and configures {@link ForwardedHeaderFilter} from them as Spring Boot does for Tomcat with
 * {@code server.forward-headers-strategy: framework}.
 */
@DisplayName("The mtls profile")
class MtlsProfileTest {

    private static final String AUTHORIZE = "https://idp.example/realms/mfa/protocol/openid-connect/auth";

    @Test
    @DisplayName("passes a redirect of a request through the gateway on as 302, as the API description says")
    void redirectsBehindTheGatewayWith302() throws Exception {
        StandardEnvironment environment = new StandardEnvironment();
        new YamlPropertySourceLoader().load("mtls", new ClassPathResource("application-mtls.yml"))
                .forEach(environment.getPropertySources()::addFirst);
        assertThat(environment.getProperty("server.forward-headers-strategy")).isEqualTo("framework");

        TomcatServerProperties tomcat = Binder.get(environment)
                .bind("server.tomcat", TomcatServerProperties.class)
                .orElseGet(TomcatServerProperties::new);
        ForwardedHeaderFilter filter = new ForwardedHeaderFilter();
        filter.setRelativeRedirects(tomcat.getServlet().isUseRelativeRedirects());

        // The gateway sends the browser's address in X-Forwarded headers with every request
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/auth/login");
        request.addHeader("X-Forwarded-Host", "localhost:4200");
        request.addHeader("X-Forwarded-Proto", "http");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> ((HttpServletResponse) res).sendRedirect(AUTHORIZE));

        assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_FOUND);
        assertThat(response.getHeader("Location")).isEqualTo(AUTHORIZE);
    }
}
