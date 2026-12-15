package com.arc_e_tect.book.sedr.familyties;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Spring Boot 4 configures Jackson 3, whose packages start with {@code tools.jackson}.
 * Jackson 2 lives in {@code com.fasterxml.jackson}, apart from the annotations, which Jackson 3 shares.
 */
class JacksonArchitectureTest {

    // The compiled classes of every source set: the test suites must not need Jackson 2 either.
    // build.gradle makes testArchitecture depend on compiling them.
    private final JavaClasses classes = new ClassFileImporter().importPath(Path.of("build", "classes", "java"));

    @Test
    void noClassShouldUseJackson2() {
        noClasses()
                .should().dependOnClassesThat().resideInAnyPackage(
                        "com.fasterxml.jackson.core..",
                        "com.fasterxml.jackson.databind..",
                        "com.fasterxml.jackson.datatype..",
                        "com.fasterxml.jackson.dataformat..",
                        "com.fasterxml.jackson.module..")
                .because("Spring Boot 4 configures Jackson 3 (tools.jackson); Jackson 2 would be a second, separately configured JSON stack")
                .check(classes);
    }
}
