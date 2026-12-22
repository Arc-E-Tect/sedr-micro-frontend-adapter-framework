package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.io.support.SpringFactoriesLoader;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The default that keeps the timeouts of the microservice call the only ones: Spring Cloud
 * Circuit Breaker's Resilience4j implementation otherwise cuts the call off after 1 second.
 */
@DisplayName("The circuit breaker's defaults")
class CircuitBreakerDefaultsTest {

    private static final String SWITCH = "mfe-adapter.microservice.circuit-breaker.enabled";
    private static final String TIME_LIMITER_OFF =
            "spring.cloud.circuitbreaker.resilience4j.disable-time-limiter-map.microservice";

    private final MockEnvironment environment = new MockEnvironment();

    @Test
    @DisplayName("are registered, so that Spring Boot applies them")
    void areRegistered() {
        // Spring Boot's own entries need arguments that only Spring Boot gives them
        assertThat(SpringFactoriesLoader.forDefaultResourceLocation().load(EnvironmentPostProcessor.class, null,
                SpringFactoriesLoader.FailureHandler.handleMessage((message, failure) -> { })))
                .hasAtLeastOneElementOfType(CircuitBreakerDefaults.class);
    }

    @Test
    @DisplayName("switch the time limiter of the microservice's breaker off when the circuit breaker is on")
    void timeLimiterOff() {
        environment.setProperty(SWITCH, "true");

        apply();

        assertThat(environment.getProperty(TIME_LIMITER_OFF)).isEqualTo("true");
        assertThat(environment.getProperty("spring.cloud.circuitbreaker.resilience4j.disable-time-limiter")).isNull();
    }

    @Test
    @DisplayName("give way to the MFA's own setting")
    void mfaDecides() {
        environment.setProperty(SWITCH, "true");
        environment.getPropertySources().addFirst(new MapPropertySource("application", Map.of(TIME_LIMITER_OFF, "false")));

        apply();

        assertThat(environment.getProperty(TIME_LIMITER_OFF)).isEqualTo("false");
    }

    @Test
    @DisplayName("set nothing when the circuit breaker is off")
    void off() {
        apply();

        assertThat(environment.getProperty(TIME_LIMITER_OFF)).isNull();
    }

    private void apply() {
        new CircuitBreakerDefaults().postProcessEnvironment(environment, new SpringApplication());
    }
}
