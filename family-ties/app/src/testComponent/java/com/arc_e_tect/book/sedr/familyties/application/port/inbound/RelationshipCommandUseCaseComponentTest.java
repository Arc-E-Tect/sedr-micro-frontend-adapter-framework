package com.arc_e_tect.book.sedr.familyties.application.port.inbound;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddPersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddRelationshipCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.RelationshipResult;

@SpringBootTest
@ActiveProfiles("testcomponent")
@Transactional
class RelationshipCommandUseCaseComponentTest {

    @Autowired
    private RelationshipCommandUseCase relationshipCommandUseCase;

    @Autowired
    private PersonCommandUseCase personCommandUseCase;

    @Test
    @DisplayName("adds a relationship through the command use-case")
    void addsRelationshipThroughUseCase() {
        personCommandUseCase.addPerson(new AddPersonCommand("John", "Smith"));
        personCommandUseCase.addPerson(new AddPersonCommand("Jane", "Smith"));

        RelationshipResult created = relationshipCommandUseCase.addRelationship(new AddRelationshipCommand("John", "Smith", "Jane", "Smith", "parent"));

        assertThat(created.id()).isNotNull();
        assertThat(created.type()).isEqualTo("PARENT");
    }
}
