package com.arc_e_tect.mfa.examples.payloadshaping;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * The repository's terminology: request and response types for what mirrors an API's schema objects,
 * and Command, Query and Result objects for what crosses the ports; no data transfer objects.
 */
class TerminologyArchitectureTest {

    private static final String BASE_PACKAGE = "com.arc_e_tect.mfa.examples.payloadshaping";

    // Main and test classes: the tests keep the terminology too.
    private final JavaClasses classes = new ClassFileImporter().importPackages(BASE_PACKAGE);

    @Test
    void noClassShouldResideInADtoPackage() {
        noClasses()
                .should().resideInAPackage("..dto..")
                .because("request and response types, and Command, Query and Result objects, each have a package of their own")
                .check(classes);
    }
}
