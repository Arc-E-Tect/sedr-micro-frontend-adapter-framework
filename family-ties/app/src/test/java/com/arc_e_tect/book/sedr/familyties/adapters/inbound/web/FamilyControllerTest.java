package com.arc_e_tect.book.sedr.familyties.adapters.inbound.web;

import com.arc_e_tect.book.sedr.familyties.application.common.NotFoundException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.ResponseEntity;

import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.request.PersonRequest;
import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.response.PersonResponse;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.FamilyQueryUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.PersonCommandUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddPersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.DeletePersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindFamilyMembersQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.PersonResult;

class FamilyControllerTest {

    private PersonCommandUseCase personCommand;
    private FamilyQueryUseCase familyQuery;
    private FamilyController controller;

    @BeforeEach
    void setUp() {
        personCommand = Mockito.mock(PersonCommandUseCase.class);
        familyQuery = Mockito.mock(FamilyQueryUseCase.class);
        controller = new FamilyController(personCommand, familyQuery);
    }

    @Test
    @DisplayName("adds a person and returns a created response")
    void addsPersonAndReturnsCreated() {
        PersonResult person = new PersonResult(UUID.randomUUID(), "John", "Smith");
        when(personCommand.addPerson(new AddPersonCommand("John", "Smith"))).thenReturn(person);
        PersonRequest request = new PersonRequest();
        request.setFirstName("John");
        request.setLastName("Smith");

        ResponseEntity<PersonResponse> response = controller.addPerson(request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getHeaders().getLocation()).hasToString("/v1/familyties/Smith");
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getFirstName()).isEqualTo("John");
    }

    @Test
    @DisplayName("reports not found when no family members exist")
    void reportsNotFoundWhenNoFamilyMembers() {
        when(familyQuery.getFamilyMembers(new FindFamilyMembersQuery("Smith", 0, 10))).thenReturn(Collections.emptyList());

        assertThatThrownBy(() -> controller.findByLastName("Smith", 0, 10))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("No persons with last name: Smith");
    }

    @Test
    @DisplayName("returns family members when present")
    void returnsFamilyMembersWhenPresent() {
        PersonResult john = new PersonResult(UUID.randomUUID(), "John", "Smith");
        when(familyQuery.getFamilyMembers(new FindFamilyMembersQuery("Smith", 0, 10))).thenReturn(List.of(john));

        ResponseEntity<List<PersonResponse>> response = controller.findByLastName("Smith", 0, 10);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).hasSize(1);
    }

    @Test
    @DisplayName("deletes a person and returns success")
    void deletesPerson() {
        ResponseEntity<Void> response = controller.delete("Smith", "John");

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        verify(personCommand).deletePerson(new DeletePersonCommand("John", "Smith"));
    }
}
