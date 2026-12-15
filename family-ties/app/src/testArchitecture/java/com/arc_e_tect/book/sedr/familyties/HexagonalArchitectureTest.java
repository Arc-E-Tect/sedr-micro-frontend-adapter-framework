package com.arc_e_tect.book.sedr.familyties;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class HexagonalArchitectureTest {

    private static final String BASE_PACKAGE = "com.arc_e_tect.book.sedr.familyties";

    private static final String[] PORT_DATA_TYPE_PACKAGES = {
            "..application.port.inbound.command..",
            "..application.port.inbound.query..",
            "..application.port.inbound.result.."
    };

    // Import all classes including transitive dependencies to check for indirect violations
    private final JavaClasses classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(BASE_PACKAGE);

    /**
     * Domain layer must only depend on Java core libraries and application core packages.
     * This rule checks ALL dependencies transitively - if domain depends on ports,
     * and ports depend on a framework, this test will fail.
     */
    @Test
    void domainShouldOnlyDependOnJavaUtilAndDomainClasses() {
        classes()
                .that().resideInAPackage("..application.domain..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("java.util..", "java.lang..", "..application.domain..", "..application.port..", "..application.common..")
                .because("Domain must only depend on Java core libraries (java.util, java.lang), domain classes, ports (interfaces), and common exceptions - including transitive dependencies")
                .check(classes);
    }

    /**
     * Ports must be interfaces and only depend on Java core libraries and domain.
     * This prevents any framework dependencies from leaking into domain through ports.
     * The Command, Query and Result objects that inbound ports exchange are the only
     * port types that are not interfaces; they live in the {@code command}, {@code query}
     * and {@code result} packages next to the inbound ports.
     */
    @Test
    void portsShouldBeInterfacesAndOnlyDependOnJavaUtilAndDomain() {
        classes()
                .that().resideInAPackage("..application.port..")
                .and().resideOutsideOfPackages(PORT_DATA_TYPE_PACKAGES)
                .should().beInterfaces()
                .because("Ports define contracts only; their Command, Query and Result objects live in the command, query and result packages")
                .check(classes);

        classes()
                .that().resideInAPackage("..application.port..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("java.util..", "java.lang..", "..application.domain..", "..application.port..")
                .because("Ports must only depend on Java core libraries and domain classes - no frameworks allowed to prevent transitive pollution")
                .check(classes);
    }

    @Test
    void coreShouldNotDependOnAdapters() {
        noClasses()
                .that().resideOutsideOfPackage("..adapters..")
                .should().dependOnClassesThat().resideInAnyPackage("..adapters..")
                .because("Adapters are outer layers and must not be referenced by domain or ports")
                .check(classes);
    }

    /**
     * Common utilities must stay pure Java to prevent framework dependencies
     * from leaking into domain through common exceptions or utilities.
     */
    @Test
    void commonShouldOnlyDependOnJavaUtil() {
        classes()
                .that().resideInAPackage("..application.common..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("java.util..", "java.lang..", "..application.common..")
                .because("Common utilities must only depend on Java core libraries - no frameworks to prevent transitive pollution")
                .check(classes);
    }

    /**
     * Additional safeguard: explicitly verify no Spring, Jakarta, or Lombok
     * dependencies exist anywhere in the core application layer (domain, ports, common).
     * This catches transitive dependencies that might slip through.
     * 
     * Note: Lombok annotations have @Retention(SOURCE) and are removed during compilation,
     * so they cannot be detected by ArchUnit's bytecode analysis. Use CheckStyle or PMD
     * with import rules if you need to enforce Lombok-free source code.
     */
    @Test
    void coreApplicationLayerShouldHaveNoFrameworkDependencies() {
        noClasses()
                .that().resideInAnyPackage("..application.domain..", "..application.port..", "..application.common..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                    "org.springframework..",
                    "jakarta..",
                    "javax.persistence..",
                    "javax.validation..",
                    "org.hibernate..",
                    "lombok..",
                    "com.fasterxml.jackson..",
                    "tools.jackson.."
                )
                .because("Core application layer must be completely free of framework dependencies, including transitive ones")
                .check(classes);
    }

    /**
     * Adapters are grouped by direction in {@code adapters.inbound} and {@code adapters.outbound}.
     * A parallel {@code adapters.in} or {@code adapters.out} package would hold a second set of
     * adapters next to the first, such as two controllers mapped to the same endpoints.
     */
    @Test
    void adaptersShouldOnlyResideInInboundAndOutboundPackages() {
        noClasses()
                .should().resideInAnyPackage("..adapters.in..", "..adapters.out..")
                .because("Adapters live in adapters.inbound or adapters.outbound; an adapters.in or adapters.out package duplicates them")
                .check(classes);
    }

    /**
     * Inbound adapters reach the application only through inbound ports.
     * They translate transport input into Command and Query objects and translate
     * Result objects into transport responses, so they never see the domain model,
     * the outbound ports, the outbound adapters or the configuration.
     */
    @Test
    void inboundAdaptersMustAccessApplicationThroughInboundPorts() {
        noClasses()
                .that().resideInAPackage("..adapters.inbound..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                    "..application.domain..",
                    "..application.port.outbound..",
                    "..adapters.outbound..",
                    "..configuration.."
                )
                .because("Inbound adapters exchange Command, Query and Result objects with inbound ports and never depend on the domain model")
                .check(classes);
    }

    /**
     * The web adapter keeps the types that mirror the API's request and response
     * schema objects in {@code web.request} and {@code web.response}.
     */
    @Test
    void webRequestAndResponseTypesShouldResideInTheirOwnPackages() {
        classes()
                .that().resideInAPackage("..adapters.inbound.web..")
                .and().haveSimpleNameEndingWith("Request")
                .should().resideInAPackage("..adapters.inbound.web.request")
                .because("Request types of the web adapter live in web.request")
                .check(classes);

        classes()
                .that().resideInAPackage("..adapters.inbound.web..")
                .and().haveSimpleNameEndingWith("Response")
                .should().resideInAPackage("..adapters.inbound.web.response")
                .because("Response types of the web adapter live in web.response")
                .check(classes);

        noClasses()
                .should().resideInAPackage("..dto..")
                .because("Request and response types mirror the API's schema objects and Command, Query and Result objects carry data across ports; neither is a DTO")
                .check(classes);
    }
}
