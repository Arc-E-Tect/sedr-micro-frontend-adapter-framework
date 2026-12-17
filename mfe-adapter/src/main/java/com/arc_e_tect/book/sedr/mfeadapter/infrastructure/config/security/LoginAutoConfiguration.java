package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.application.service.LogoutApplicationService;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.LogoutUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.TokenRevocationPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.UserTokenRefreshPort;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.OutboundHttpClients;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.AuthenticationController;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login.OidcLogin;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login.PagesAfterLogin;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.OidcTokenRefreshAdapter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.OidcTokenRevocationAdapter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientAutoConfiguration;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * The login capability, {@code mfe-adapter.security.login.enabled=true}: the login with
 * OpenID Connect through Spring Security's OAuth 2.0 client, and the logout.
 *
 * <p>The client is configured with Spring Boot's {@code spring.security.oauth2.client.*},
 * the page after the login with {@code mfe-adapter.login.*}.
 *
 * <p>Requires the session capability; without it the application does not start.
 * The plug points are Spring Security's: a {@link ClientRegistrationRepository} bean of
 * the application, which must be iterable and hold one registration, replaces the
 * properties, and the beans that Spring Security's OAuth 2.0 login looks up itself, such
 * as an {@code OAuth2UserService}, work as documented there.
 * A {@link UserTokenRefreshPort} bean replaces the refresh of the user token, and a
 * {@link TokenRevocationPort} or {@link LogoutUserUseCase} bean the logout.
 */
@AutoConfiguration(before = OAuth2ClientAutoConfiguration.class)
@ConditionalOnProperty(prefix = "mfe-adapter.security.login", name = "enabled", havingValue = "true")
@EnableConfigurationProperties({MfeAdapterProperties.class, OAuth2ClientProperties.class})
public class LoginAutoConfiguration {

    public LoginAutoConfiguration(MfeAdapterProperties mfeAdapterProperties) {
        Prerequisites.require(mfeAdapterProperties.getSecurity().getSession().isEnabled(),
                "mfe-adapter.security.login.enabled", "mfe-adapter.security.session.enabled");
    }

    @Bean
    @ConditionalOnMissingBean
    public ClientRegistrationRepository clientRegistrationRepository(OAuth2ClientProperties properties) {
        return LoginClientRegistrations.of(properties);
    }

    /** The login as a part of the security filter chain. */
    @Bean
    @ConditionalOnMissingBean
    public OidcLogin oidcLogin(ClientRegistrationRepository clientRegistrations,
                               CsrfTokenRepository csrfTokens,
                               MfeAdapterProperties mfeAdapterProperties,
                               OutboundHttpClients httpClients,
                               ObjectProvider<OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest>> codeExchange,
                               ObjectProvider<OAuth2UserService<OidcUserRequest, OidcUser>> users) {
        return new OidcLogin(clientRegistrations, csrfTokens, new PagesAfterLogin(mfeAdapterProperties.getLogin()),
                codeExchange.getIfAvailable(() -> OidcProviderClients.codeExchange(httpClients)),
                users.getIfAvailable(() -> OidcProviderClients.users(httpClients)));
    }

    @Bean
    @ConditionalOnMissingBean
    public TokenRevocationPort tokenRevocationPort(
            @Qualifier("oidcProviderWebClient") WebClient oidcProviderWebClient,
            ClientRegistrationRepository clientRegistrations) {
        return new OidcTokenRevocationAdapter(oidcProviderWebClient, clientRegistrations);
    }

    @Bean
    @ConditionalOnMissingBean
    public UserTokenRefreshPort userTokenRefreshPort(ClientRegistrationRepository clientRegistrations,
                                                     OutboundHttpClients httpClients) {
        return new OidcTokenRefreshAdapter(clientRegistrations, OidcProviderClients.refresh(httpClients));
    }

    @Bean
    @ConditionalOnMissingBean
    public LogoutUserUseCase logoutUserUseCase(TokenRevocationPort tokenRevocation) {
        return new LogoutApplicationService(tokenRevocation);
    }

    @Bean
    @ConditionalOnMissingBean
    public AuthenticationController authenticationController(LogoutUserUseCase logoutUserUseCase) {
        return new AuthenticationController(logoutUserUseCase);
    }
}
