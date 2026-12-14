package com.arc_e_tect.book.sedr.familyties.application.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.arc_e_tect.book.sedr.familyties.application.port.inbound.FamilyQueryUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.PersonCommandUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.RelationshipCommandUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.RelationshipQueryUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddPersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddRelationshipCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.DeletePersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindFamilyMembersQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindRelationsQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.PersonResult;

@SpringBootTest
@ActiveProfiles("testcomponent")
@Transactional
class FamilyTiesServiceComponentTest {

    @Autowired
    private PersonCommandUseCase personCommandUseCase;

    @Autowired
    private FamilyQueryUseCase familyQueryUseCase;

    @Autowired
    private RelationshipCommandUseCase relationshipCommandUseCase;

    @Autowired
    private RelationshipQueryUseCase relationshipQueryUseCase;

    @Test
    @DisplayName("adds a person and makes them queryable by last name")
    void addsPersonAndFindsByLastName() {
        PersonResult created = personCommandUseCase.addPerson(new AddPersonCommand("John", "Smith"));

        List<PersonResult> results = familyQueryUseCase.getFamilyMembers(new FindFamilyMembersQuery("Smith", 0, 10));

        assertThat(created.id()).isNotNull();
        assertThat(results)
                .extracting(PersonResult::firstName, PersonResult::lastName)
                .contains(tuple("John", "Smith"));
    }

    @Test
    @DisplayName("deletes a person so they no longer appear in family members")
    void deletesPersonAndRemovesFromFamilyMembers() {
        personCommandUseCase.addPerson(new AddPersonCommand("Jane", "Doe"));

        personCommandUseCase.deletePerson(new DeletePersonCommand("Jane", "Doe"));

        List<PersonResult> results = familyQueryUseCase.getFamilyMembers(new FindFamilyMembersQuery("Doe", 0, 10));
        assertThat(results).isEmpty();
    }

    @Test
    @DisplayName("adds a relationship and returns related people")
    void addsRelationshipAndFindsRelations() {
        personCommandUseCase.addPerson(new AddPersonCommand("John", "Smith"));
        personCommandUseCase.addPerson(new AddPersonCommand("Jane", "Smith"));

        relationshipCommandUseCase.addRelationship(new AddRelationshipCommand("John", "Smith", "Jane", "Smith", "parent"));

        List<PersonResult> relations = relationshipQueryUseCase.findRelations(new FindRelationsQuery("Smith", "parent"));

        assertThat(relations)
                .extracting(PersonResult::firstName, PersonResult::lastName)
                .contains(tuple("John", "Smith"), tuple("Jane", "Smith"));
    }
}
