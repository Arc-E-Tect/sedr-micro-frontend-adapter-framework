package com.arc_e_tect.mfa.framework.infrastructure.config.security;

import com.arc_e_tect.mfa.framework.infrastructure.config.OutboundHttpClients;
import com.arc_e_tect.sedr.utils.jacoco.marker.ExcludeFromJacocoGeneratedCodeCoverage;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.ReactorClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.oauth2.client.endpoint.AbstractOAuth2AuthorizationGrantRequest;
import org.springframework.security.oauth2.client.endpoint.AbstractRestClientOAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.OAuth2RefreshTokenGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.RestClientRefreshTokenTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;

/**
 * Spring Security's clients for the OIDC Provider, set up as Spring Security does it itself,
 * but with the timeouts of {@link OutboundHttpClients}: its own have none.
 */
final class OidcProviderClients {

    private OidcProviderClients() {
    }

    static OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> codeExchange(
            OutboundHttpClients httpClients) {
        return withTimeouts(new RestClientAuthorizationCodeTokenResponseClient(), httpClients);
    }

    static OAuth2AccessTokenResponseClient<OAuth2RefreshTokenGrantRequest> refresh(OutboundHttpClients httpClients) {
        return withTimeouts(new RestClientRefreshTokenTokenResponseClient(), httpClients);
    }

    static OAuth2UserService<OidcUserRequest, OidcUser> users(OutboundHttpClients httpClients) {
        // A RestTemplate, which Spring Framework 7.1 marks for removal: Spring Security 7.2's DefaultOAuth2UserService
        // takes only RestOperations, so the removal gate lets this one use pass
        @SuppressWarnings("removal")
        RestTemplate userInfo = new RestTemplate(requests(httpClients));
        userInfo.setErrorHandler(new OAuth2ErrorResponseErrorHandler());
        DefaultOAuth2UserService users = new DefaultOAuth2UserService();
        users.setRestOperations(userInfo);
        OidcUserService oidcUsers = new OidcUserService();
        oidcUsers.setOauth2UserService(users);
        return oidcUsers;
    }

    private static <T extends AbstractOAuth2AuthorizationGrantRequest> OAuth2AccessTokenResponseClient<T> withTimeouts(
            AbstractRestClientOAuth2AccessTokenResponseClient<T> client, OutboundHttpClients httpClients) {
        client.setRestClient(RestClient.builder()
                .requestFactory(requests(httpClients))
                .configureMessageConverters(converters -> converters
                        .addCustomConverter(new FormHttpMessageConverter())
                        .addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
                .defaultStatusHandler(HttpStatusCode::isError, OidcProviderClients::readAsOAuth2Error)
                .build());
        return client;
    }

    /**
     * The provider's error answer, as Spring Security reads it: an OAuth 2.0 error, for a 4xx or 5xx status.
     * Excluded from the coverage gate: Spring Security's handler always ends by throwing, and JaCoCo counts a line
     * whose call ends in an exception as uncovered. OidcProviderClientsTest's refreshRefused tests the behaviour,
     * and the mutation gate checks it.
     */
    @ExcludeFromJacocoGeneratedCodeCoverage
    private static void readAsOAuth2Error(HttpRequest request, ClientHttpResponse response) throws IOException {
        new OAuth2ErrorResponseErrorHandler().handleError(request.getURI(), request.getMethod(), response);
    }

    private static ReactorClientHttpRequestFactory requests(OutboundHttpClients httpClients) {
        return new ReactorClientHttpRequestFactory(httpClients.client(OutboundHttpClients.OIDC_PROVIDER));
    }
}
