package com.arc_e_tect.examples.mfeadapter.infrastructure.config;

import com.arc_e_tect.examples.mfeadapter.domain.spi.CachedReads;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.time.Clock;

/**
 * Spring configuration that registers the cached reads.
 *
 * <p>Active only when the {@code resilience} Spring profile is set.
 * The framework picks the bean up twice: as a
 * {@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.ResponseTransformer}, which keeps the
 * good answers, and as the {@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.FallbackStrategy}
 * of the circuit breaker, which answers from them.
 */
@Configuration
@Profile("resilience")
public class ResilienceConfiguration {

    // Enough for this example; each kept answer holds its whole body in memory
    private static final int MAX_KEPT_ANSWERS = 1_000;

    @Bean
    public CachedReads cachedReads() {
        return new CachedReads(Clock.systemUTC(), MAX_KEPT_ANSWERS);
    }
}
