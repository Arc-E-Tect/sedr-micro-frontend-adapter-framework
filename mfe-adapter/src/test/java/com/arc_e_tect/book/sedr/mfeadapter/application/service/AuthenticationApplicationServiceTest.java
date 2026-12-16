package com.arc_e_tect.book.sedr.mfeadapter.application.service;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.IdentityProviderPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthenticationApplicationService")
class AuthenticationApplicationServiceTest {

    private static final UserToken USER_TOKEN =
            new UserToken("tok-abc", Instant.now().plusSeconds(300), "user-123");

    @Mock
    private IdentityProviderPort identityProvider;

    private AuthenticationApplicationService service;

    @BeforeEach
    void setUp() {
        service = new AuthenticationApplicationService(identityProvider);
    }

    @Test
    @DisplayName("authenticate – exchanges the code and returns the user token")
    void authenticate_returnsUserToken() {
        when(identityProvider.exchangeCodeForToken("auth-code", "http://localhost/auth/callback"))
                .thenReturn(USER_TOKEN);

        assertThat(service.authenticate("auth-code", "http://localhost/auth/callback")).isEqualTo(USER_TOKEN);
    }

    @Test
    @DisplayName("logout – revokes the user token")
    void logout_revokesUserToken() {
        service.logout(USER_TOKEN);

        verify(identityProvider).revokeToken(USER_TOKEN);
    }
}
