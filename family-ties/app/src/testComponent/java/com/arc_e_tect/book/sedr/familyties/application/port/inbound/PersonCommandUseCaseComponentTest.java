package com.arc_e_tect.book.sedr.familyties.application.port.inbound;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddPersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.DeletePersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindFamilyMembersQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.PersonResult;


@SpringBootTest
@ActiveProfiles("testcomponent")
@Transactional
class PersonCommandUseCaseComponentTest {

    @Autowired
    private PersonCommandUseCase personCommandUseCase;

    @Autowired
    private FamilyQueryUseCase familyQueryUseCase;

    @Test
    @DisplayName("adds a person through the command use-case")
    void addsPersonThroughUseCase() {
        PersonResult created = personCommandUseCase.addPerson(new AddPersonCommand("John", "Smith"));

        assertThat(created.id()).isNotNull();
        assertThat(created.firstName()).isEqualTo("John");
        assertThat(created.lastName()).isEqualTo("Smith");
    }

    @Test
    @DisplayName("deletes a person through the command use-case")
    void deletesPersonThroughUseCase() {
        personCommandUseCase.addPerson(new AddPersonCommand("Jane", "Doe"));

        personCommandUseCase.deletePerson(new DeletePersonCommand("Jane", "Doe"));

        List<PersonResult> results = familyQueryUseCase.getFamilyMembers(new FindFamilyMembersQuery("Doe", 0, 10));
        assertThat(results).isEmpty();
    }
}
