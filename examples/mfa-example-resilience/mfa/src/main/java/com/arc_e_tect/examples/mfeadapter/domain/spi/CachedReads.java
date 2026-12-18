package com.arc_e_tect.examples.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.application.exception.UpstreamTimeoutException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.MicroserviceFailure;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.DefaultFallbackStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.FallbackStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.ResponseTransformer;
import org.springframework.core.Ordered;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads keep working while the microservice is down: the last good answer of every read is
 * kept, and answers that read when the microservice can't give one.
 *
 * <p>As a {@link ResponseTransformer} it keeps every {@code 200 OK} answer to a {@code GET},
 * before other transformers change it.
 * As the {@link FallbackStrategy} it answers a read from what it kept, with
 * {@code Cache-Status} (RFC 9211) and {@code Age} (RFC 9111), so the MFE can tell.
 * Writes, and reads it has no answer for, go to the framework's {@link DefaultFallbackStrategy}.
 *
 * <p>The answers are kept in memory and shared by every user: fine for this example, which has
 * no users. An MFA with users keeps them per user, so nobody gets someone else's answer.
 */
public class CachedReads implements ResponseTransformer, FallbackStrategy, Ordered {

    private static final String CACHE_STATUS = "Cache-Status";

    private final FallbackStrategy framework = new DefaultFallbackStrategy();
    private final Clock clock;
    private final Map<String, Kept> kept;

    /**
     * @param clock      the time at which an answer is kept, for its age
     * @param maxEntries the most answers to keep; the one used least recently goes first
     */
    public CachedReads(Clock clock, int maxEntries) {
        this.clock = clock;
        // In access order, so the eldest entry is the one used least recently
        this.kept = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Kept> eldest) {
                return size() > maxEntries;
            }
        };
    }

    @Override
    public ProxiedResponse transform(ProxiedResponse response, ProxiedRequest originalRequest) {
        // Its own answers pass by too; keeping them again would make them look new
        if (isRead(originalRequest) && response.getStatusCode() == 200
                && !response.getHeaders().containsKey(CACHE_STATUS)) {
            synchronized (kept) {
                kept.put(key(originalRequest), new Kept(response, clock.instant()));
            }
        }
        return response;
    }

    @Override
    public ProxiedResponse fallback(ProxiedRequest request, MicroserviceFailure failure) {
        Kept answer = null;
        if (isRead(request)) {
            synchronized (kept) {
                answer = kept.get(key(request));
            }
        }
        if (answer == null) {
            return framework.fallback(request, failure);
        }
        Map<String, List<String>> headers = new LinkedHashMap<>(answer.response().getHeaders());
        headers.put(CACHE_STATUS, List.of("MFA; hit; detail=" + detail(failure)));
        headers.put("Age", List.of(Long.toString(Duration.between(answer.at(), clock.instant()).toSeconds())));
        return ProxiedResponse.builder()
                .statusCode(answer.response().getStatusCode())
                .headers(headers)
                .body(answer.response().getBody())
                .build();
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    private static boolean isRead(ProxiedRequest request) {
        return "GET".equals(request.getMethod());
    }

    private static String key(ProxiedRequest request) {
        String query = request.getQueryString();
        return query == null || query.isEmpty() ? request.getPath() : request.getPath() + "?" + query;
    }

    private static String detail(MicroserviceFailure failure) {
        return switch (failure) {
            case MicroserviceFailure.CircuitOpen open -> "circuit-open";
            case MicroserviceFailure.Unavailable unavailable ->
                    unavailable.cause() instanceof UpstreamTimeoutException ? "timeout" : "unreachable";
            case MicroserviceFailure.FailedAnswer failed -> "failed-answer";
        };
    }

    private record Kept(ProxiedResponse response, Instant at) {
    }
}
