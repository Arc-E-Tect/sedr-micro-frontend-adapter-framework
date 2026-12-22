package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

/**
 * The defaults that come with the catch-all controller switched off, with the lowest
 * precedence, so that an MFA's own settings win.
 *
 * <p>With the catch-all off, a request that none of the MFA's controllers maps reaches no
 * controller that the framework's error handling applies to, and Spring Boot answers it with
 * its own error body. Spring Boot's problem details are switched on, so that such a request
 * gets RFC 9457 problem details, as every other error of the MFA does: {@code 404}, or
 * {@code 405} for a method that isn't mapped on a mapped path.
 */
public class CatchAllProxyDefaults implements EnvironmentPostProcessor {

    static final String SWITCH = "mfe-adapter.catch-all-proxy.enabled";

    private static final String PROBLEM_DETAILS = "spring.mvc.problemdetails.enabled";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.getProperty(SWITCH, Boolean.class, true)) {
            environment.getPropertySources().addLast(
                    new MapPropertySource("mfeAdapterCatchAllProxyDefaults", Map.of(PROBLEM_DETAILS, "true")));
        }
    }
}
