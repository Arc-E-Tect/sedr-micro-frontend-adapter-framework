package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.MicroserviceClientPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RoutingStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.TokenRelay;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.headers.HeaderPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The microservice client follows the switch of token relay, also when the application has a
 * {@link TokenRelay} of its own.
 */
@DisplayName("MfeAdapterAutoConfiguration, the microservice client's token relay")
class MicroserviceClientTokenRelayTest {

    private static final String RELAY_HEADER = "X-Own-Relay";
    private static final TokenRelay OWN_RELAY = (headers, token) -> headers.set(RELAY_HEADER, token.tokenValue());

    @Test
    @DisplayName("token relay off and a TokenRelay of the application's own → the microservice receives no token")
    void offWithOwnRelay() {
        ClientRequest request = forwardedWith(false, OWN_RELAY);

        assertThat(request.headers().containsHeader(RELAY_HEADER)).isFalse();
    }

    @Test
    @DisplayName("token relay on and a TokenRelay of the application's own → the application's relay sets the token")
    void onWithOwnRelay() {
        ClientRequest request = forwardedWith(true, OWN_RELAY);

        assertThat(request.headers().getFirst(RELAY_HEADER)).isEqualTo("an-inner-token");
    }

    // Forwards a request with an inner token, and returns the request that reached the microservice
    private static ClientRequest forwardedWith(boolean tokenRelay, TokenRelay relay) {
        MfeAdapterProperties properties = new MfeAdapterProperties();
        properties.getMicroservice().setBaseUrl("http://microservice.example.com");
        properties.getSecurity().getSession().setEnabled(true);
        properties.getSecurity().getTokenExchange().setEnabled(true);
        properties.getSecurity().getTokenRelay().setEnabled(tokenRelay);

        AtomicReference<ClientRequest> sent = new AtomicReference<>();
        WebClient microservice = WebClient.builder()
                .exchangeFunction(request -> {
                    sent.set(request);
                    return Mono.just(ClientResponse.create(HttpStatus.OK).build());
                })
                .build();
        StaticListableBeanFactory beans = new StaticListableBeanFactory(Map.of("ownTokenRelay", relay));

        MicroserviceClientPort client = new MfeAdapterAutoConfiguration().microserviceClientPort(microservice,
                properties, beans.getBeanProvider(RoutingStrategy.class), beans.getBeanProvider(TokenRelay.class),
                new HeaderPolicy(properties));
        client.forward(ProxiedRequest.builder().method("GET").path("/v1/familyties").build(),
                new InnerToken("an-inner-token", Map.of(), Instant.now().plusSeconds(300)));

        return sent.get();
    }
}
