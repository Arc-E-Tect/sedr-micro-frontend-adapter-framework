package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.ErrorResponseException;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The catch-all controller: it checks that the MFA exposes the operation, and leaves the
 * forwarding to the {@link MfeAdapterProxy}.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("MfeAdapterProxyController")
class MfeAdapterProxyControllerTest {

    @Mock
    private MfeAdapterProxy proxy;

    @Test
    @DisplayName("an operation that the MFA exposes → forwarded by the proxy, whose answer it returns")
    void exposedOperation_isForwarded() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1/persons");
        ResponseEntity<byte[]> answer = ResponseEntity.ok("[]".getBytes());
        when(proxy.forward(request)).thenReturn(answer);
        MfeAdapterProxyController controller = new MfeAdapterProxyController(proxy, exposing("/v1/persons"));

        assertThat(controller.proxy(request)).isSameAs(answer);
    }

    @Test
    @DisplayName("an operation that the MFA doesn't expose → 404, and nothing is forwarded")
    void operationNotExposed_isNotForwarded() {
        MfeAdapterProxyController controller = new MfeAdapterProxyController(proxy, exposing("/v1/persons"));

        assertThatThrownBy(() -> controller.proxy(new MockHttpServletRequest("GET", "/v1/secrets")))
                .isInstanceOfSatisfying(ErrorResponseException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
        verifyNoInteractions(proxy);
    }

    private static ExposedOperations exposing(String path) {
        MfeAdapterProperties.ExposedOperations.Operation operation = new MfeAdapterProperties.ExposedOperations.Operation();
        operation.setMethods(Set.of(HttpMethod.GET));
        operation.setPath(path);
        MfeAdapterProperties.ExposedOperations operations = new MfeAdapterProperties.ExposedOperations();
        operations.getOperations().add(operation);
        return ExposedOperations.of(operations, false);
    }
}
