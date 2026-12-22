package com.arc_e_tect.examples.mfeadapter;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterProxy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Each operation of the MFA's contract has a mapping of its own, which forwards the request
 * with the framework's {@link MfeAdapterProxy}. That the mappings match the contract is checked
 * in the build, by the API-Only detectors and the contract tests.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("FamilyTiesController")
class FamilyTiesControllerTest {

    private static final ResponseEntity<byte[]> ANSWER = ResponseEntity.ok("{}".getBytes());

    @Mock
    private MfeAdapterProxy proxy;

    private final MockHttpServletRequest request = new MockHttpServletRequest();

    private FamilyTiesController controller;

    @BeforeEach
    void setUp() throws Exception {
        when(proxy.forward(request)).thenReturn(ANSWER);
        controller = new FamilyTiesController(proxy);
    }

    @Test
    @DisplayName("addPerson forwards, and returns the microservice's answer")
    void addPerson() throws Exception {
        assertThat(controller.addPerson(request)).isSameAs(ANSWER);
    }

    @Test
    @DisplayName("findByLastName forwards, and returns the microservice's answer")
    void findByLastName() throws Exception {
        assertThat(controller.findByLastName(request)).isSameAs(ANSWER);
    }

    @Test
    @DisplayName("deletePerson forwards, and returns the microservice's answer")
    void deletePerson() throws Exception {
        assertThat(controller.deletePerson(request)).isSameAs(ANSWER);
    }

    @Test
    @DisplayName("addRelationship forwards, and returns the microservice's answer")
    void addRelationship() throws Exception {
        assertThat(controller.addRelationship(request)).isSameAs(ANSWER);
    }

    @Test
    @DisplayName("findRelations forwards, and returns the microservice's answer")
    void findRelations() throws Exception {
        assertThat(controller.findRelations(request)).isSameAs(ANSWER);
    }
}
