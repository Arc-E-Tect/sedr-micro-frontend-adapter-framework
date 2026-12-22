package com.arc_e_tect.book.sedr.mfeadapter;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Path;
import java.util.Arrays;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Each of the framework's test levels is a test suite of its own (see CONTRIBUTING.md#test-levels), and
 * a test sits in the suite of its level: a unit test starts no Spring context and uses no MockMvc or
 * ArchUnit, a web-layer test goes through MockMvc, and an auto-configuration test through
 * ApplicationContextRunner.
 */
@DisplayName("Every test sits in the suite of its level")
class TestLevelsTest {

    private static final String MOCK_MVC = "org.springframework.test.web.servlet..";
    private static final String CONTEXT_RUNNER = "org.springframework.boot.test.context.runner..";
    private static final String SPRING_BOOT_TEST = "org.springframework.boot.test.context.SpringBootTest";
    private static final String ARCH_UNIT = "com.tngtech.archunit..";

    @Test
    @DisplayName("unit tests start no Spring context, and use no MockMvc and no ArchUnit")
    void unitTests() {
        ArchRule rule = noClasses()
                .should().dependOnClassesThat().resideInAnyPackage(MOCK_MVC, CONTEXT_RUNNER, ARCH_UNIT)
                .orShould().dependOnClassesThat().haveFullyQualifiedName(SPRING_BOOT_TEST)
                .because("those tests belong in testWeb, testAutoConfiguration, testArchitecture or reference-app's testComponent");

        rule.check(testsOf("test"));
    }

    @Test
    @DisplayName("web-layer tests go through MockMvc, without starting the application")
    void webTests() {
        ArchRule rule = classes().that().haveSimpleNameEndingWith("Test")
                .should().dependOnClassesThat().resideInAPackage(MOCK_MVC)
                .andShould().notBeAnnotatedWith(SPRING_BOOT_TEST)
                .because("a test that starts the application is a component test, in reference-app's testComponent");

        rule.check(testsOf("testWeb"));
    }

    @Test
    @DisplayName("auto-configuration tests go through ApplicationContextRunner")
    void autoConfigurationTests() {
        ArchRule rule = classes().that().haveSimpleNameEndingWith("Test")
                .should().dependOnClassesThat().resideInAPackage(CONTEXT_RUNNER);

        rule.check(testsOf("testAutoConfiguration"));
    }

    /** The compiled classes of a test suite, from the directories the build passes in. */
    private static JavaClasses testsOf(String suite) {
        String directories = System.getProperty("test-level." + suite);
        if (directories == null) {
            throw new IllegalStateException("The build passes no classes for test suite " + suite);
        }
        Path[] paths = Arrays.stream(directories.split(File.pathSeparator))
                .filter(directory -> !directory.isBlank())
                .map(Path::of)
                .filter(path -> path.toFile().exists())
                .toArray(Path[]::new);
        return new ClassFileImporter().importPaths(paths);
    }
}
