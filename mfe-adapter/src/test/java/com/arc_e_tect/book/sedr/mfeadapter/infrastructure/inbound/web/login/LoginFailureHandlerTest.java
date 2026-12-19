package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The answer to a login that fails, by what made it fail: the failure itself, or its cause.
 */
@DisplayName("LoginFailureHandler")
class LoginFailureHandlerTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    @DisplayName("a page that isn't allowed → 400")
    void pageNotAllowed() throws IOException {
        assertProblem(failure(new PageNotAllowedException()), 400, "The redirect_uri is not allowed");
    }

    @Test
    @DisplayName("the OIDC Provider doesn't respond in time → 504")
    void timeout() throws IOException {
        assertProblem(failure(new SocketTimeoutException("read timed out")), 504,
                "The OIDC provider did not respond in time");
    }

    @Test
    @DisplayName("the OIDC Provider can't be reached → 503")
    void unavailable() throws IOException {
        assertProblem(failure(new ResourceAccessException("refused", new ConnectException())), 503,
                "The OIDC provider is unavailable");
        assertProblem(failure(new UpstreamUnavailableException("OIDC provider", new ConnectException())), 503,
                "The OIDC provider is unavailable");
    }

    @Test
    @DisplayName("the OIDC Provider's answer is of no use → 502")
    void badResponse() throws IOException {
        String detail = "The OIDC provider returned an unusable response";
        assertProblem(failure(new RestClientException("unreadable")), 502, detail);
        assertProblem(failure(new BadUpstreamResponseException("OIDC provider", new IllegalStateException())), 502, detail);
        assertProblem(failure(new JwtException("the keys couldn't be fetched")), 502, detail);
    }

    @Test
    @DisplayName("an ID token that is wrong → 401, without saying why")
    void badIdToken() throws IOException {
        assertProblem(failure(new BadJwtException("the signature is wrong")), 401, "The login failed");
    }

    @Test
    @DisplayName("any other failure, such as a callback that fails a check → 401, without saying why")
    void otherFailure() throws IOException {
        assertProblem(new BadCredentialsException("state mismatch"), 401, "The login failed");
        assertProblem(new BadCredentialsException(null), 401, "The login failed");
    }

    private static AuthenticationException failure(Throwable cause) {
        return new AuthenticationServiceException("login failed", new IllegalStateException("wrapped", cause));
    }

    private static void assertProblem(AuthenticationException failure, int status, String detail) throws IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/auth/callback");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new LoginFailureHandler().onAuthenticationFailure(request, response, failure);

        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        JsonNode problem = JSON.readTree(response.getContentAsByteArray());
        assertThat(problem.get("status").asInt()).isEqualTo(status);
        assertThat(problem.get("detail").asString()).isEqualTo(detail);
        assertThat(problem.get("instance").asString()).isEqualTo("/auth/callback");
    }
}
