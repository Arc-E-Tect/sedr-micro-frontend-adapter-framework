package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.DefaultFallbackStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.FallbackStrategy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.resilience.MicroserviceCircuitBreaker;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The circuit breaker around the microservice call, with
 * {@code mfe-adapter.microservice.circuit-breaker.enabled=true}.
 *
 * <p>The MFA brings an implementation of Spring Cloud Circuit Breaker, such as
 * {@code spring-cloud-starter-circuitbreaker-resilience4j}; without one it doesn't start.
 * The breaker is named {@code microservice}, and answers through the MFA's
 * {@link FallbackStrategy} bean, or the {@link DefaultFallbackStrategy}.
 */
@AutoConfiguration
@ConditionalOnBooleanProperty(CircuitBreakerAutoConfiguration.SWITCH)
public class CircuitBreakerAutoConfiguration {

    static final String SWITCH = "mfe-adapter.microservice.circuit-breaker.enabled";
    private static final String SPRING_CLOUD = "org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory";

    private static InvalidConfigurationPropertyValueException noImplementation() {
        return new InvalidConfigurationPropertyValueException(SWITCH, true,
                "it requires a Spring Cloud Circuit Breaker implementation, "
                        + "such as spring-cloud-starter-circuitbreaker-resilience4j");
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = SPRING_CLOUD)
    static class WithSpringCloud {

        @Bean
        @ConditionalOnMissingBean
        MicroserviceCircuitBreaker microserviceCircuitBreaker(ObjectProvider<CircuitBreakerFactory<?, ?>> implementations,
                                                              ObjectProvider<FallbackStrategy> fallback) {
            CircuitBreakerFactory<?, ?> implementation = implementations.getIfAvailable();
            if (implementation == null) {
                throw noImplementation();
            }
            return new MicroserviceCircuitBreaker(implementation.create("microservice"),
                    fallback.getIfAvailable(DefaultFallbackStrategy::new));
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnMissingClass(SPRING_CLOUD)
    static class WithoutSpringCloud {

        WithoutSpringCloud() {
            throw noImplementation();
        }
    }
}
