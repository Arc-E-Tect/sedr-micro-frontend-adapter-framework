package com.arc_e_tect.book.sedr.familyties.adapters.inbound.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collections;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.arc_e_tect.book.sedr.familyties.application.port.inbound.FamilyQueryUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.PersonCommandUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddPersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindFamilyMembersQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.PersonResult;

@ExtendWith(MockitoExtension.class)
@ActiveProfiles("testcomponent")
class FamilyControllerComponentTest {

    @Mock
    private PersonCommandUseCase personCommandUseCase;

    @Mock
    private FamilyQueryUseCase familyQueryUseCase;

    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        FamilyController controller = new FamilyController(personCommandUseCase, familyQueryUseCase);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new RestExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("returns 404 when no family members are found")
    void returnsNotFoundWhenNoFamilyMembers() throws Exception {
        given(familyQueryUseCase.getFamilyMembers(any(FindFamilyMembersQuery.class))).willReturn(Collections.emptyList());

        mockMvc.perform(get("/v1/familyties/lastnames/Unknown").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("accepts names of 100 characters, the limit the API documents")
    void acceptsNamesOfOneHundredCharacters() throws Exception {
        String name = "a".repeat(100);
        given(personCommandUseCase.addPerson(any(AddPersonCommand.class))).willReturn(new PersonResult(UUID.randomUUID(), name, name));

        mockMvc.perform(post("/v1/familyties").contentType(MediaType.APPLICATION_JSON).content(personJson(name, name)))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("rejects a first name longer than 100 characters with 400")
    void rejectsFirstNameLongerThanOneHundredCharacters() throws Exception {
        mockMvc.perform(post("/v1/familyties").contentType(MediaType.APPLICATION_JSON).content(personJson("a".repeat(101), "Smith")))
                .andExpect(status().isBadRequest());

        then(personCommandUseCase).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("rejects a last name longer than 100 characters with 400")
    void rejectsLastNameLongerThanOneHundredCharacters() throws Exception {
        mockMvc.perform(post("/v1/familyties").contentType(MediaType.APPLICATION_JSON).content(personJson("John", "a".repeat(101))))
                .andExpect(status().isBadRequest());

        then(personCommandUseCase).shouldHaveNoInteractions();
    }

    private static String personJson(String firstName, String lastName) {
        return "{\"firstName\":\"" + firstName + "\",\"lastName\":\"" + lastName + "\"}";
    }
}
