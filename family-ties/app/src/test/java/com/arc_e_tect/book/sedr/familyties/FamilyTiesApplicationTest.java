package com.arc_e_tect.book.sedr.familyties;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * The application as it starts with its own configuration: the schema comes from the migrations,
 * not from Hibernate.
 */
@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:testdb")
class FamilyTiesApplicationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Environment environment;

    @Test
    @DisplayName("loads the Spring application context")
    void contextLoads() {
        // This test ensures the Spring context can be loaded, which covers the @SpringBootApplication annotation
        assertThat(true).isTrue();
    }

    @Test
    @DisplayName("invokes SpringApplication.run from main")
    void mainMethodStartsSpringApplication() {
        // Test that main method can be invoked
        try (var mockStatic = mockStatic(SpringApplication.class)) {
            FamilyTiesApplication.main(new String[]{});
            mockStatic.verify(() -> SpringApplication.run(FamilyTiesApplication.class, new String[]{}));
        }
    }

    @Test
    @DisplayName("Flyway's migrations create the schema at startup, and Hibernate only checks the entities against it")
    void schemaFromMigrations() {
        Integer applied = jdbc.queryForObject(
                "select count(*) from \"flyway_schema_history\" where \"success\" = true", Integer.class);

        assertThat(applied).isPositive();
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
    }

    @Test
    @DisplayName("the server's own error page sends no exception message to the client")
    void errorPageWithoutMessage() {
        assertThat(environment.getProperty("server.error.include-message", "never")).isEqualTo("never");
    }
}
