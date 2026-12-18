package com.arc_e_tect.examples.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamUnavailableException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.MicroserviceFailure;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.Ordered;

import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Cached reads")
class CachedReadsTest {

    private static final String SMITH = "/v1/familyties/lastnames/Smith";
    private static final UpstreamUnavailableException UNREACHABLE =
            new UpstreamUnavailableException("microservice", new ConnectException("Connection refused"));
    private static final MicroserviceFailure OPEN = new MicroserviceFailure.CircuitOpen(new RuntimeException("open"));

    private final MovableClock clock = new MovableClock();
    private final CachedReads cachedReads = new CachedReads(clock, 10);

    @Test
    @DisplayName("answer a read that worked before, with the microservice's status, headers and body")
    void answersFromTheCache() {
        ProxiedResponse good = answer(200, "[\"Smith\"]");
        cachedReads.transform(good, get(SMITH));

        ProxiedResponse cached = cachedReads.fallback(get(SMITH), OPEN);

        assertThat(cached.getStatusCode()).isEqualTo(200);
        assertThat(new String(cached.getBody(), StandardCharsets.UTF_8)).isEqualTo("[\"Smith\"]");
        assertThat(cached.getHeaders()).containsEntry("Content-Type", List.of("application/json"));
    }

    @Test
    @DisplayName("say that the answer comes from the MFA's cache, and how old it is (RFC 9211, RFC 9111)")
    void marksTheAnswer() {
        cachedReads.transform(answer(200, "[]"), get(SMITH));
        clock.advance(Duration.ofSeconds(42));

        ProxiedResponse cached = cachedReads.fallback(get(SMITH), OPEN);

        assertThat(cached.getHeaders())
                .containsEntry("Cache-Status", List.of("MFA; hit; detail=circuit-open"))
                .containsEntry("Age", List.of("42"));
    }

    @Test
    @DisplayName("say why the MFA answers from its cache")
    void detail() {
        cachedReads.transform(answer(200, "[]"), get(SMITH));

        assertThat(cacheStatus(new MicroserviceFailure.Unavailable(UNREACHABLE)))
                .isEqualTo("MFA; hit; detail=unreachable");
        assertThat(cacheStatus(new MicroserviceFailure.Unavailable(
                new UpstreamTimeoutException("microservice", new RuntimeException()))))
                .isEqualTo("MFA; hit; detail=timeout");
        assertThat(cacheStatus(new MicroserviceFailure.FailedAnswer(answer(503, ""))))
                .isEqualTo("MFA; hit; detail=failed-answer");
    }

    @Test
    @DisplayName("tell reads apart by their query string")
    void queryString() {
        cachedReads.transform(answer(200, "[\"page 1\"]"), get(SMITH, "page=1"));

        assertThat(cachedReads.fallback(get(SMITH, "page=1"), OPEN).getBody())
                .isEqualTo("[\"page 1\"]".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> cachedReads.fallback(get(SMITH, "page=2"), OPEN))
                .isInstanceOf(UpstreamUnavailableException.class);
    }

    @Test
    @DisplayName("keep the age of the first answer when their own answer passes by again")
    void ownAnswerIsNotKept() {
        cachedReads.transform(answer(200, "[]"), get(SMITH));
        clock.advance(Duration.ofSeconds(10));
        cachedReads.transform(cachedReads.fallback(get(SMITH), OPEN), get(SMITH));
        clock.advance(Duration.ofSeconds(5));

        assertThat(cachedReads.fallback(get(SMITH), OPEN).getHeaders()).containsEntry("Age", List.of("15"));
    }

    @Test
    @DisplayName("keep as many answers as they may, and forget the one used least recently")
    void bounded() {
        CachedReads two = new CachedReads(clock, 2);
        two.transform(answer(200, "[\"a\"]"), get("/a"));
        two.transform(answer(200, "[\"b\"]"), get("/b"));
        two.fallback(get("/a"), OPEN);
        two.transform(answer(200, "[\"c\"]"), get("/c"));

        assertThat(two.fallback(get("/a"), OPEN).getStatusCode()).isEqualTo(200);
        assertThat(two.fallback(get("/c"), OPEN).getStatusCode()).isEqualTo(200);
        assertThatThrownBy(() -> two.fallback(get("/b"), OPEN)).isInstanceOf(UpstreamUnavailableException.class);
    }

    @Test
    @DisplayName("pass every answer on unchanged")
    void passesAnswersOn() {
        ProxiedResponse good = answer(200, "[]");

        assertThat(cachedReads.transform(good, get(SMITH))).isSameAs(good);
    }

    @Test
    @DisplayName("keep the microservice's own answer, before other response transformers change it")
    void firstTransformer() {
        assertThat(cachedReads.getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);
    }

    @Nested
    @DisplayName("don't keep")
    class DontKeep {

        @ParameterizedTest(name = "{0}")
        @ValueSource(ints = {204, 302, 404, 500, 503})
        @DisplayName("an answer that isn't 200 OK:")
        void otherAnswers(int status) {
            cachedReads.transform(answer(status, ""), get(SMITH));

            assertThatThrownBy(() -> cachedReads.fallback(get(SMITH), OPEN))
                    .isInstanceOf(UpstreamUnavailableException.class);
        }

        @Test
        @DisplayName("the answer to a write")
        void writes() {
            cachedReads.transform(answer(200, "{}"), request("POST", SMITH, null));

            assertThatThrownBy(() -> cachedReads.fallback(get(SMITH), OPEN))
                    .isInstanceOf(UpstreamUnavailableException.class);
        }
    }

    @Nested
    @DisplayName("leave it to the framework's default")
    class Default {

        @Test
        @DisplayName("a write, also when a read of the same path is kept: 503 when the circuit is open")
        void write() {
            cachedReads.transform(answer(200, "[]"), get(SMITH));

            assertThatThrownBy(() -> cachedReads.fallback(request("POST", SMITH, null), OPEN))
                    .isInstanceOf(UpstreamUnavailableException.class)
                    .hasMessage("The microservice is unavailable");
        }

        @Test
        @DisplayName("a read without a kept answer: the failure the framework gives it")
        void unknownRead() {
            assertThatThrownBy(() -> cachedReads.fallback(get(SMITH), new MicroserviceFailure.Unavailable(UNREACHABLE)))
                    .isSameAs(UNREACHABLE);
        }

        @Test
        @DisplayName("a read without a kept answer, when the microservice answered 503: that answer")
        void unknownReadWithFailedAnswer() {
            ProxiedResponse overloaded = answer(503, "");

            assertThat(cachedReads.fallback(get(SMITH), new MicroserviceFailure.FailedAnswer(overloaded)))
                    .isSameAs(overloaded);
        }
    }

    private String cacheStatus(MicroserviceFailure failure) {
        return cachedReads.fallback(get(SMITH), failure).getHeaders().get("Cache-Status").getFirst();
    }

    private static ProxiedRequest get(String path) {
        return get(path, null);
    }

    private static ProxiedRequest get(String path, String query) {
        return request("GET", path, query);
    }

    private static ProxiedRequest request(String method, String path, String query) {
        return ProxiedRequest.builder().method(method).path(path).queryString(query)
                .headers(Map.of()).body(new byte[0]).build();
    }

    private static ProxiedResponse answer(int status, String body) {
        return ProxiedResponse.builder()
                .statusCode(status)
                .headers(Map.of("Content-Type", List.of("application/json")))
                .body(body.getBytes(StandardCharsets.UTF_8))
                .build();
    }

    private static final class MovableClock extends Clock {

        private Instant now = Instant.parse("2026-12-18T12:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
