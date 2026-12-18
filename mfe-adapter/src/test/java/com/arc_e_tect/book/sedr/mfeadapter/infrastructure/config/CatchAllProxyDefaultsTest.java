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
 * The default that answers a request no controller maps with problem details when the
 * catch-all controller is off: Spring Boot otherwise answers it with its own error body.
 */
@DisplayName("The catch-all proxy's defaults")
class CatchAllProxyDefaultsTest {

    private static final String SWITCH = "mfe-adapter.catch-all-proxy.enabled";
    private static final String PROBLEM_DETAILS = "spring.mvc.problemdetails.enabled";

    private final MockEnvironment environment = new MockEnvironment();

    @Test
    @DisplayName("are registered, so that Spring Boot applies them")
    void areRegistered() {
        // Spring Boot's own entries need arguments that only Spring Boot gives them
        assertThat(SpringFactoriesLoader.forDefaultResourceLocation().load(EnvironmentPostProcessor.class, null,
                SpringFactoriesLoader.FailureHandler.handleMessage((message, failure) -> { })))
                .hasAtLeastOneElementOfType(CatchAllProxyDefaults.class);
    }

    @Test
    @DisplayName("switch Spring Boot's problem details on when the catch-all is off")
    void problemDetailsOn() {
        environment.setProperty(SWITCH, "false");

        apply();

        assertThat(environment.getProperty(PROBLEM_DETAILS)).isEqualTo("true");
    }

    @Test
    @DisplayName("give way to the MFA's own setting")
    void mfaDecides() {
        environment.setProperty(SWITCH, "false");
        environment.getPropertySources().addFirst(new MapPropertySource("application", Map.of(PROBLEM_DETAILS, "false")));

        apply();

        assertThat(environment.getProperty(PROBLEM_DETAILS)).isEqualTo("false");
    }

    @Test
    @DisplayName("set nothing when the catch-all is on, as it is by default")
    void catchAllOn() {
        apply();

        assertThat(environment.getProperty(PROBLEM_DETAILS)).isNull();
    }

    @Test
    @DisplayName("set nothing when the catch-all is switched on explicitly")
    void catchAllSwitchedOn() {
        environment.setProperty(SWITCH, "true");

        apply();

        assertThat(environment.getProperty(PROBLEM_DETAILS)).isNull();
    }

    private void apply() {
        new CatchAllProxyDefaults().postProcessEnvironment(environment, new SpringApplication());
    }
}
