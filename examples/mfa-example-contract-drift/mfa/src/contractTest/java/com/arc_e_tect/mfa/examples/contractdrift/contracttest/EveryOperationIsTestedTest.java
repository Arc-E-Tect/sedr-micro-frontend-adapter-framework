package com.arc_e_tect.mfa.examples.contractdrift.contracttest;

import com.arc_e_tect.mfa.examples.contractdrift.contract.ContractManifest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every operation of the contract has its contract tests run.
 *
 * <p>The API-Only TranscriberJ generates the tests of each operation as an interface,
 * {@code <Operation>ContractTests}, whose tests run only in a class that implements it.
 * The Doppelganger API Detector finds the tests in the generated interfaces, so it cannot see
 * an operation whose interface no class implements: this test does.
 */
@DisplayName("Every operation of the contract")
class EveryOperationIsTestedTest {

    private static final String OPERATION = "Operation";
    private static final String CONTRACT_PACKAGE = ContractManifest.class.getPackageName();
    private static final String THIS_PACKAGE = EveryOperationIsTestedTest.class.getPackageName();

    @Test
    @DisplayName("has a class here that runs its generated contract tests")
    void hasItsContractTestsRun() throws ClassNotFoundException {
        List<String> untested = new ArrayList<>();
        for (String operation : operations()) {
            Class<?> tests = Class.forName(CONTRACT_PACKAGE + ".restdocs." + operation + "ContractTests");
            if (implementationsOf(tests).isEmpty()) {
                untested.add(operation);
            }
        }

        assertThat(untested)
                .as("operations whose %sContractTests no class in %s implements", "<Operation>", THIS_PACKAGE)
                .isEmpty();
    }

    // The operations, from the generated manifest: GetUserOperation is getUser's
    private static List<String> operations() {
        return ContractManifest.ENTRIES.stream()
                .map(ContractManifest.Entry::className)
                .filter(name -> name.endsWith(OPERATION))
                .map(name -> name.substring(0, name.length() - OPERATION.length()))
                .toList();
    }

    private static Set<String> implementationsOf(Class<?> tests) {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
                return definition.getMetadata().isConcrete();
            }
        };
        scanner.addIncludeFilter(new AssignableTypeFilter(tests));
        return scanner.findCandidateComponents(THIS_PACKAGE).stream()
                .map(BeanDefinition::getBeanClassName)
                .collect(Collectors.toSet());
    }
}
