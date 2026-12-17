package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.OutboundHttpClients;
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
                .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
                .build());
        return client;
    }

    private static ReactorClientHttpRequestFactory requests(OutboundHttpClients httpClients) {
        return new ReactorClientHttpRequestFactory(httpClients.client(OutboundHttpClients.OIDC_PROVIDER));
    }
}
