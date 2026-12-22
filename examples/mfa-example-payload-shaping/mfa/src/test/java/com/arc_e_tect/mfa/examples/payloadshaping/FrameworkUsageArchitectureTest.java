package com.arc_e_tect.mfa.examples.payloadshaping;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The example consumes the MFE Adapter framework as a library: it holds only
 * its own configuration and SPI implementations, no copy of the framework.
 */
@DisplayName("Framework usage")
class FrameworkUsageArchitectureTest {

    private static final String FRAMEWORK_PACKAGE = "com.arc_e_tect.mfa.framework";
    private static final String EXAMPLE_PACKAGE = "com.arc_e_tect.mfa.examples.payloadshaping";

    @Test
    @DisplayName("the framework is on the classpath")
    void frameworkIsOnTheClasspath() {
        assertThat(simpleNames(new ClassFileImporter().importPackages(FRAMEWORK_PACKAGE)))
                .as("classes in %s", FRAMEWORK_PACKAGE)
                .isNotEmpty();
    }

    @Test
    @DisplayName("the example contains no copy of a framework class")
    void containsNoCopyOfTheFramework() {
        Set<String> framework = simpleNames(new ClassFileImporter().importPackages(FRAMEWORK_PACKAGE));
        Set<String> example = simpleNames(new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(EXAMPLE_PACKAGE));

        assertThat(example)
                .as("classes in %s with the name of a framework class", EXAMPLE_PACKAGE)
                .doesNotContainAnyElementsOf(framework);
    }

    private static Set<String> simpleNames(JavaClasses classes) {
        return classes.stream()
                .filter(c -> !c.isNestedClass() && !c.isAnonymousClass())
                .map(JavaClass::getSimpleName)
                .collect(Collectors.toSet());
    }
}
