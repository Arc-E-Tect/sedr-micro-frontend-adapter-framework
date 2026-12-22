package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ApiKeyScope;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GatewayScopes")
class GatewayScopesTest {

    @Test
    @DisplayName("hasScope grants a request whose verified scope is one of the given scopes")
    void hasScope_grantsMatchingScope() {
        AuthorizationManager<RequestAuthorizationContext> writeOrAudit =
                GatewayScopes.hasScope(ApiKeyScope.WRITE, ApiKeyScope.AUDIT);

        assertThat(granted(writeOrAudit, ApiKeyScope.WRITE)).isTrue();
        assertThat(granted(writeOrAudit, ApiKeyScope.AUDIT)).isTrue();
    }

    @Test
    @DisplayName("hasScope denies a request with another verified scope")
    void hasScope_deniesOtherScope() {
        assertThat(granted(GatewayScopes.hasScope(ApiKeyScope.WRITE), ApiKeyScope.READ)).isFalse();
    }

    @Test
    @DisplayName("hasScope denies a request without a verified scope")
    void hasScope_deniesUnverifiedRequest() {
        assertThat(granted(GatewayScopes.hasScope(ApiKeyScope.READ), null)).isFalse();
    }

    private static boolean granted(AuthorizationManager<RequestAuthorizationContext> manager, ApiKeyScope scope) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/familyties");
        if (scope != null) {
            request.setAttribute(GatewayTrustFilter.SCOPE_ATTRIBUTE, scope);
        }
        return manager.authorize(() -> null, new RequestAuthorizationContext(request)).isGranted();
    }
}
