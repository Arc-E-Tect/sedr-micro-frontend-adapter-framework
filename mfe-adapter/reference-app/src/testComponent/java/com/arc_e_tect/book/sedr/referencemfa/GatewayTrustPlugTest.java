package com.arc_e_tect.book.sedr.referencemfa;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.ApiKeyScope;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.GatewayTrustVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A security capability's default replaced by an alternative, in the running
 * application: gateway trust is switched on, and the application's own
 * {@link GatewayTrustVerifier} bean takes the place of the framework's header check.
 */
@SpringBootTest(properties = {
        "mfe-adapter.security.gateway-trust.enabled=true",
        "mfe-adapter.security.login.enabled=false",
        "mfe-adapter.security.session.enabled=false",
        "mfe-adapter.security.token-exchange.enabled=false",
        "mfe-adapter.security.token-relay.enabled=false"
})
@ActiveProfiles("test")
@DisplayName("An alternative GatewayTrustVerifier replaces the default")
class GatewayTrustPlugTest {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private HandleRequestUseCase handleRequestUseCase;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        given(handleRequestUseCase.handle(any(), any()))
                .willReturn(ProxiedResponse.builder().statusCode(200).build());
    }

    @Test
    @DisplayName("a request the alternative trusts reaches the proxy")
    void trustedByAlternative_isProxied() throws Exception {
        mockMvc.perform(get("/v1/familyties/lastnames/Smith").header("X-Own-Proof", "proof"))
                .andExpect(status().isOk());

        then(handleRequestUseCase).should().handle(any(), any());
    }

    @Test
    @DisplayName("a request with only the default header is rejected: the default no longer decides")
    void onlyDefaultHeader_isRejected() throws Exception {
        mockMvc.perform(get("/v1/familyties/lastnames/Smith").header("X-API-Key-Validated", "true"))
                .andExpect(status().isForbidden());

        then(handleRequestUseCase).shouldHaveNoInteractions();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class OwnGatewayTrust {

        @Bean
        GatewayTrustVerifier ownGatewayTrustVerifier() {
            return request -> "proof".equals(request.getHeader("X-Own-Proof"))
                    ? Optional.of(ApiKeyScope.READ)
                    : Optional.empty();
        }
    }
}
