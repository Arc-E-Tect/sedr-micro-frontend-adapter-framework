package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import com.arc_e_tect.book.sedr.mfeadapter.application.service.AuthenticationApplicationService;
import com.arc_e_tect.book.sedr.mfeadapter.application.service.MfeAdapterRequestApplicationService;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.AuthenticateUserUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.IdentityProviderPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.InnerTokenServicePort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.MicroserviceClientPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.SessionStorePort;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.AuthenticationController;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterProxyController;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.ApiKeyValidationFilter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter.ApiKeyValidator;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.AuthorizationServiceAdapter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.MicroserviceRestClientAdapter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.http.OidcProviderAdapter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.persistence.adapter.SessionStoreAdapter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * The framework's auto-configuration, as a consuming application gets it:
 * found through Spring Boot's auto-configuration registration, without
 * component scanning of the framework's packages.
 */
@DisplayName("MfeAdapter auto-configuration")
class MfeAdapterAutoConfigurationTest {

    private static final String FRAMEWORK_PACKAGE = "com.arc_e_tect.book.sedr.mfeadapter";

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    PropertyPlaceholderAutoConfiguration.class,
                    JacksonAutoConfiguration.class,
                    DataSourceAutoConfiguration.class,
                    DataSourceTransactionManagerAutoConfiguration.class,
                    HibernateJpaAutoConfiguration.class,
                    DataJpaRepositoriesAutoConfiguration.class,
                    TransactionAutoConfiguration.class,
                    TaskSchedulingAutoConfiguration.class,
                    WebMvcAutoConfiguration.class,
                    SecurityAutoConfiguration.class,
                    ServletWebSecurityAutoConfiguration.class))
            .withConfiguration(AutoConfigurations.of(frameworkAutoConfigurations()))
            .withUserConfiguration(ConsumerApplication.class)
            .withPropertyValues(
                    "spring.datasource.url=jdbc:h2:mem:autoconfig-test;DB_CLOSE_DELAY=-1",
                    "mfe-adapter.microservice.base-url=http://localhost:8082",
                    "mfe-adapter.authorization-service.base-url=http://localhost:8181",
                    "mfe-adapter.oidc-provider.issuer-uri=http://localhost:8090");

    @Test
    @DisplayName("is registered as a Spring Boot auto-configuration")
    void isRegistered() {
        assertThat(frameworkAutoConfigurations()).isNotEmpty();
    }

    @Nested
    @DisplayName("by default")
    class Defaults {

        @Test
        @DisplayName("provides the request pipeline, the proxy controller and the API-key filter")
        void providesPipeline() {
            contextRunner.run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(MfeAdapterProperties.class);
                assertThat(context).getBean(HandleRequestUseCase.class)
                        .isInstanceOf(MfeAdapterRequestApplicationService.class);
                assertThat(context).getBean(MicroserviceClientPort.class)
                        .isInstanceOf(MicroserviceRestClientAdapter.class);
                assertThat(context).hasSingleBean(MfeAdapterProxyController.class);
                assertThat(context).hasSingleBean(ApiKeyValidationFilter.class);
                assertThat(context).hasBean("microserviceWebClient");
            });
        }

        @Test
        @DisplayName("provides sessions and login")
        void providesSessions() {
            contextRunner.run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).getBean(SessionStorePort.class)
                        .isInstanceOf(SessionStoreAdapter.class);
                assertThat(context).getBean(AuthenticateUserUseCase.class)
                        .isInstanceOf(AuthenticationApplicationService.class);
                assertThat(context).getBean(IdentityProviderPort.class)
                        .isInstanceOf(OidcProviderAdapter.class);
                assertThat(context).hasSingleBean(AuthenticationController.class);
                assertThat(context).hasBean("oidcProviderWebClient");
            });
        }

        @Test
        @DisplayName("provides the inner-token exchange")
        void providesInnerTokenExchange() {
            contextRunner.run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).getBean(InnerTokenServicePort.class)
                        .isInstanceOf(AuthorizationServiceAdapter.class);
                assertThat(context).hasBean("authorizationServiceWebClient");
            });
        }

        @Test
        @DisplayName("provides the framework's security filter chain")
        void providesSecurityFilterChain() {
            contextRunner.run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(SecurityFilterChain.class);
            });
        }

        @Test
        @DisplayName("provides no API-key validator: API-key validation is opt-in")
        void providesNoApiKeyValidator() {
            contextRunner.run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(ApiKeyValidator.class);
            });
        }
    }

    @Nested
    @DisplayName("switched off by property")
    class SwitchedOff {

        @Test
        @DisplayName("mfe-adapter.session.required=false: no sessions and no login")
        void sessionsOff() {
            contextRunner.withPropertyValues("mfe-adapter.session.required=false").run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(SessionStorePort.class);
                assertThat(context).doesNotHaveBean(AuthenticateUserUseCase.class);
                assertThat(context).doesNotHaveBean(IdentityProviderPort.class);
                assertThat(context).doesNotHaveBean(AuthenticationController.class);
                assertThat(context).doesNotHaveBean("oidcProviderWebClient");
                assertThat(context).hasSingleBean(HandleRequestUseCase.class);
            });
        }

        @Test
        @DisplayName("mfe-adapter.authorization-service.required=false: no inner-token exchange")
        void innerTokenExchangeOff() {
            contextRunner.withPropertyValues("mfe-adapter.authorization-service.required=false").run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(InnerTokenServicePort.class);
                assertThat(context).doesNotHaveBean("authorizationServiceWebClient");
                assertThat(context).hasSingleBean(HandleRequestUseCase.class);
            });
        }
    }

    @Nested
    @DisplayName("steps aside for a user-defined bean")
    class UserDefinedBeans {

        @Test
        @DisplayName("SessionStorePort")
        void sessionStore() {
            SessionStorePort own = mock(SessionStorePort.class);
            contextRunner.withBean(SessionStorePort.class, () -> own).run(context ->
                    assertThat(context).getBean(SessionStorePort.class).isSameAs(own));
        }

        @Test
        @DisplayName("IdentityProviderPort")
        void identityProvider() {
            IdentityProviderPort own = mock(IdentityProviderPort.class);
            contextRunner.withBean(IdentityProviderPort.class, () -> own).run(context ->
                    assertThat(context).getBean(IdentityProviderPort.class).isSameAs(own));
        }

        @Test
        @DisplayName("InnerTokenServicePort")
        void innerTokenService() {
            InnerTokenServicePort own = mock(InnerTokenServicePort.class);
            contextRunner.withBean(InnerTokenServicePort.class, () -> own).run(context ->
                    assertThat(context).getBean(InnerTokenServicePort.class).isSameAs(own));
        }

        @Test
        @DisplayName("MicroserviceClientPort")
        void microserviceClient() {
            MicroserviceClientPort own = mock(MicroserviceClientPort.class);
            contextRunner.withBean(MicroserviceClientPort.class, () -> own).run(context ->
                    assertThat(context).getBean(MicroserviceClientPort.class).isSameAs(own));
        }

        @Test
        @DisplayName("HandleRequestUseCase")
        void handleRequestUseCase() {
            HandleRequestUseCase own = mock(HandleRequestUseCase.class);
            contextRunner.withBean(HandleRequestUseCase.class, () -> own).run(context ->
                    assertThat(context).getBean(HandleRequestUseCase.class).isSameAs(own));
        }

        @Test
        @DisplayName("the microservice WebClient")
        void microserviceWebClient() {
            WebClient own = WebClient.create("http://own.example");
            contextRunner.withBean("microserviceWebClient", WebClient.class, () -> own).run(context ->
                    assertThat(context.getBean("microserviceWebClient")).isSameAs(own));
        }

        @Test
        @DisplayName("SecurityFilterChain")
        void securityFilterChain() {
            contextRunner.withUserConfiguration(OwnSecurityConfiguration.class).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(SecurityFilterChain.class);
                assertThat(context).hasBean("ownSecurityFilterChain");
            });
        }
    }

    /**
     * Stands in for the consuming application's {@code @SpringBootApplication},
     * which registers the application's own package for JPA and the like.
     */
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage
    static class ConsumerApplication {
    }

    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    static class OwnSecurityConfiguration {

        @org.springframework.context.annotation.Bean
        SecurityFilterChain ownSecurityFilterChain(HttpSecurity http) throws Exception {
            return http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll()).build();
        }
    }

    private static Class<?>[] frameworkAutoConfigurations() {
        List<Class<?>> classes = new ArrayList<>();
        for (String name : ImportCandidates.load(AutoConfiguration.class,
                MfeAdapterAutoConfigurationTest.class.getClassLoader())) {
            if (name.startsWith(FRAMEWORK_PACKAGE)) {
                try {
                    classes.add(Class.forName(name));
                } catch (ClassNotFoundException e) {
                    throw new IllegalStateException("Registered auto-configuration not found: " + name, e);
                }
            }
        }
        return classes.toArray(Class<?>[]::new);
    }
}
