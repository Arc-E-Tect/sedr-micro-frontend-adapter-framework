package com.arc_e_tect.book.sedr.mfeadapter;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

/**
 * The dependency direction of the hexagonal architecture (architecture guide, Layer Responsibilities).
 *
 * <p>Dependencies point inwards: the infrastructure depends on the application and the domain,
 * the application on the domain, and the domain on neither.
 * The domain and the application don't depend on a framework either, so an MFA can use its plug points
 * and its model without Spring.
 */
class HexagonalArchitectureTest {

    private static final String BASE_PACKAGE = "com.arc_e_tect.book.sedr.mfeadapter";
    private static final String DOMAIN = BASE_PACKAGE + ".domain..";
    private static final String APPLICATION = BASE_PACKAGE + ".application..";
    private static final String INFRASTRUCTURE = BASE_PACKAGE + ".infrastructure..";

    private final JavaClasses classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(BASE_PACKAGE);

    @Test
    void dependenciesShouldPointInwards() {
        layeredArchitecture()
                .consideringOnlyDependenciesInLayers()
                .layer("Domain").definedBy(DOMAIN)
                .layer("Application").definedBy(APPLICATION)
                .layer("Infrastructure").definedBy(INFRASTRUCTURE)
                .whereLayer("Infrastructure").mayNotBeAccessedByAnyLayer()
                .whereLayer("Application").mayOnlyBeAccessedByLayers("Infrastructure")
                .whereLayer("Domain").mayOnlyBeAccessedByLayers("Application", "Infrastructure")
                .because("the domain is the core of the hexagon, and the infrastructure adapts it to the outside world")
                .check(classes);
    }

    @Test
    void domainAndApplicationShouldNotDependOnSpring() {
        noClasses()
                .that().resideInAnyPackage(DOMAIN, APPLICATION)
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework..")
                .because("the domain and the application must not depend on any infrastructure framework (architecture guide)")
                .check(classes);
    }
}
