package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

/**
 * The defaults of the circuit breaker around the microservice, with the lowest precedence, so
 * that an MFA's own settings win.
 *
 * <p>Spring Cloud Circuit Breaker's Resilience4j implementation cuts a call off after 1 second,
 * by default; its time limiter is off for the breaker named {@code microservice}, so that the
 * microservice's timeouts, under {@code spring.http}, are the only ones.
 */
public class CircuitBreakerDefaults implements EnvironmentPostProcessor {

    private static final String TIME_LIMITER_OFF =
            "spring.cloud.circuitbreaker.resilience4j.disable-time-limiter-map.microservice";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.getProperty(CircuitBreakerAutoConfiguration.SWITCH, Boolean.class, false)) {
            environment.getPropertySources().addLast(
                    new MapPropertySource("mfeAdapterCircuitBreakerDefaults", Map.of(TIME_LIMITER_OFF, "true")));
        }
    }
}
