package com.arc_e_tect.book.sedr.familyties.adapters.inbound.web;

import static org.assertj.core.api.Assertions.assertThat;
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

import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.response.PersonResponse;
import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.response.RelationshipResponse;
import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.request.RelationshipRequest;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.RelationshipCommandUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.RelationshipQueryUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddRelationshipCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindRelationsQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.PersonResult;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.RelationshipResult;

class RelationshipControllerTest {

    private RelationshipCommandUseCase commandUseCase;
    private RelationshipQueryUseCase queryUseCase;
    private RelationshipController controller;

    @BeforeEach
    void setUp() {
        commandUseCase = Mockito.mock(RelationshipCommandUseCase.class);
        queryUseCase = Mockito.mock(RelationshipQueryUseCase.class);
        controller = new RelationshipController(commandUseCase, queryUseCase);
    }

    @Test
    @DisplayName("adds a relationship and returns success")
    void addsRelationship() {
        RelationshipResult relationship = new RelationshipResult(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "SPOUSE");
        when(commandUseCase.addRelationship(new AddRelationshipCommand("John", "Smith", "Jane", "Smith", "spouse"))).thenReturn(relationship);
        RelationshipRequest request = new RelationshipRequest();
        request.setFromFirstName("John");
        request.setFromLastName("Smith");
        request.setToFirstName("Jane");
        request.setToLastName("Smith");
        request.setType("spouse");

        ResponseEntity<RelationshipResponse> response = controller.addRelationship(request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getId()).isEqualTo(relationship.id());
        assertThat(response.getBody().getFromPersonId()).isEqualTo(relationship.fromPersonId());
        assertThat(response.getBody().getToPersonId()).isEqualTo(relationship.toPersonId());
        assertThat(response.getBody().getType()).isEqualTo("spouse");
        verify(commandUseCase).addRelationship(new AddRelationshipCommand("John", "Smith", "Jane", "Smith", "spouse"));
    }

    @Test
    @DisplayName("returns not found when no relations are present")
    void returnsNotFoundWhenNoRelations() {
        when(queryUseCase.findRelations(new FindRelationsQuery("Smith", "sibling"))).thenReturn(Collections.emptyList());

        ResponseEntity<List<PersonResponse>> response = controller.findRelations("sibling", "Smith");

        assertThat(response.getStatusCode().is4xxClientError()).isTrue();
    }

    @Test
    @DisplayName("returns relations when present")
    void returnsRelationsWhenPresent() {
        PersonResult relative = new PersonResult(UUID.randomUUID(), "John", "Smith");
        when(queryUseCase.findRelations(new FindRelationsQuery("Smith", "sibling"))).thenReturn(List.of(relative));

        ResponseEntity<List<PersonResponse>> response = controller.findRelations("sibling", "Smith");

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).hasSize(1);
    }
}
