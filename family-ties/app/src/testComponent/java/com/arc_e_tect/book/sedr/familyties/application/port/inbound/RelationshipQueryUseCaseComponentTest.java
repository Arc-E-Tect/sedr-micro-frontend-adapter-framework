package com.arc_e_tect.book.sedr.familyties.application.port.inbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddPersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddRelationshipCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindRelationsQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.PersonResult;


@SpringBootTest
@ActiveProfiles("testcomponent")
@Transactional
class RelationshipQueryUseCaseComponentTest {

    @Autowired
    private RelationshipQueryUseCase relationshipQueryUseCase;

    @Autowired
    private RelationshipCommandUseCase relationshipCommandUseCase;

    @Autowired
    private PersonCommandUseCase personCommandUseCase;

    @Test
    @DisplayName("finds related people through the query use-case")
    void findsRelatedPeopleThroughUseCase() {
        personCommandUseCase.addPerson(new AddPersonCommand("John", "Smith"));
        personCommandUseCase.addPerson(new AddPersonCommand("Jane", "Smith"));

        relationshipCommandUseCase.addRelationship(new AddRelationshipCommand("John", "Smith", "Jane", "Smith", "parent"));

        List<PersonResult> results = relationshipQueryUseCase.findRelations(new FindRelationsQuery("Smith", "parent"));

        assertThat(results)
                .extracting(PersonResult::firstName, PersonResult::lastName)
                .contains(tuple("John", "Smith"), tuple("Jane", "Smith"));
    }
}
