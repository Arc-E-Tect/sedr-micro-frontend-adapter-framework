package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.AuthenticateUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.IdentityProviderPort;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

/**
 * Handles the OAuth2 Authorization Code flow with the OIDC Provider:
 * <ul>
 *   <li>{@code GET /auth/login} – redirects the user-agent to the OIDC Provider.</li>
 *   <li>{@code GET /auth/callback} – exchanges the authorization code for a
 *       user token and starts a session with it.</li>
 *   <li>{@code POST /auth/logout} – ends the session and revokes the user token
 *       at the OIDC Provider.</li>
 * </ul>
 */
@RestController
@RequestMapping("/auth")
public class AuthenticationController {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationController.class);

    private final AuthenticateUserUseCase authenticateUserUseCase;
    private final IdentityProviderPort identityProvider;

    public AuthenticationController(AuthenticateUserUseCase authenticateUserUseCase,
                                     IdentityProviderPort identityProvider) {
        this.authenticateUserUseCase = authenticateUserUseCase;
        this.identityProvider = identityProvider;
    }

    /**
     * Initiates the authorization-code flow by redirecting to the OIDC Provider.
     *
     * @param redirectAfterLogin URI the MFE wants to return to after login
     */
    @GetMapping("/login")
    public ResponseEntity<Void> login(
            @RequestParam(value = "redirect_uri", required = false,
                    defaultValue = "/") String redirectAfterLogin,
            HttpServletRequest request) {

        String state = UUID.randomUUID().toString();
        String callbackUri = buildCallbackUri(request);
        String authUrl = identityProvider.buildAuthorizationUrl(callbackUri, state);

        log.debug("Redirecting to OIDC Provider: {}", authUrl);
        return ResponseEntity.status(302)
                .location(URI.create(authUrl))
                .build();
    }

    /**
     * Handles the OIDC Provider callback: starts a session with the user's token.
     *
     * @param code  the authorization code from the OIDC Provider
     * @param state the CSRF state value (validated in production by PKCE or session)
     */
    @GetMapping("/callback")
    public ResponseEntity<Void> callback(
            @RequestParam("code") String code,
            @RequestParam(value = "state", required = false) String state,
            HttpServletRequest request,
            HttpServletResponse response) {

        String callbackUri = buildCallbackUri(request);
        UserToken userToken = authenticateUserUseCase.authenticate(code, callbackUri);
        UserSession.start(request, response, userToken);

        log.info("Session started for subject '{}', redirecting to /", userToken.subject());
        return ResponseEntity.status(302)
                .location(URI.create("/"))
                .build();
    }

    /**
     * Logs the user out: revokes the user token and ends the session, which expires
     * its cookie.
     * The session is kept when the OIDC Provider can't revoke the token.
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        UserSession.userToken(request).ifPresent(authenticateUserUseCase::logout);
        UserSession.end(request);
        return ResponseEntity.noContent().build();
    }

    // -----------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------

    private String buildCallbackUri(HttpServletRequest request) {
        return UriComponentsBuilder
                .fromUriString(request.getRequestURL().toString())
                .replacePath("/auth/callback")
                .replaceQuery(null)
                .build()
                .toUriString();
    }
}
