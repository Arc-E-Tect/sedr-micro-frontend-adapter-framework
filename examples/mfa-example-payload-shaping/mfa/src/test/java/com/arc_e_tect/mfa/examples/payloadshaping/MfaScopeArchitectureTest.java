package com.arc_e_tect.mfa.examples.payloadshaping;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Architecture rules that keep the MFA within the scope of the pattern.
 *
 * <p>An MFA serves one MFE and talks to one microservice over HTTP
 * (whitepaper, section 5).
 * It doesn't consume the event streams of other microservices, keep their data,
 * or apply domain logic to it (section 5.4).
 */
class MfaScopeArchitectureTest {

    private static final String BASE_PACKAGE = "com.arc_e_tect.mfa.examples.payloadshaping";

    private final JavaClasses classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(BASE_PACKAGE);

    @Test
    void mfaShouldNotDependOnKafka() {
        noClasses()
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework.kafka..", "org.apache.kafka..")
                .because("An MFA talks to its one microservice over HTTP and consumes no event streams (whitepaper, sections 5 and 5.4)")
                .check(classes);
    }

    @Test
    void mfaShouldNotKeepReferenceData() {
        noClasses()
                .should().haveSimpleNameContaining("ReferenceData")
                .orShould().haveSimpleNameContaining("Kafka")
                .because("An MFA keeps no copy of another microservice's data and has no event-stream configuration (whitepaper, sections 5 and 5.4)")
                .check(classes);
    }
}
