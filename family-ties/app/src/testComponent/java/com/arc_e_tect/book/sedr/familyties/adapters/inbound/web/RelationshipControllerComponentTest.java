package com.arc_e_tect.book.sedr.familyties.adapters.inbound.web;

import com.arc_e_tect.book.sedr.familyties.application.port.inbound.RelationshipCommandUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.RelationshipQueryUseCase;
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

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddRelationshipCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindRelationsQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.PersonResult;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.RelationshipResult;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
@ActiveProfiles("testcomponent")
class RelationshipControllerComponentTest {

	@Mock
	private RelationshipCommandUseCase commandUseCase;

	@Mock
	private RelationshipQueryUseCase queryUseCase;

	private MockMvc mockMvc;

	@BeforeEach
	void setup() {
		RelationshipController controller = new RelationshipController(commandUseCase, queryUseCase);
		mockMvc = MockMvcBuilders.standaloneSetup(controller)
				.setControllerAdvice(new RestExceptionHandler())
				.build();
	}

	@Test
	@DisplayName("creates a relationship via the REST endpoint")
	void createsRelationship() throws Exception {
		RelationshipResult created = new RelationshipResult(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "PARENT");
		given(commandUseCase.addRelationship(new AddRelationshipCommand("John", "Smith", "Jane", "Smith", "parent"))).willReturn(created);

		String payload = "{" +
				"\"fromFirstName\":\"John\"," +
				"\"fromLastName\":\"Smith\"," +
				"\"toFirstName\":\"Jane\"," +
				"\"toLastName\":\"Smith\"," +
				"\"type\":\"parent\"" +
				"}";

		mockMvc.perform(post("/v1/familyties/relationships")
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(created.id().toString()))
				.andExpect(jsonPath("$.fromPersonId").value(created.fromPersonId().toString()))
				.andExpect(jsonPath("$.toPersonId").value(created.toPersonId().toString()))
				.andExpect(jsonPath("$.type").value("parent"));

		then(commandUseCase).should().addRelationship(new AddRelationshipCommand("John", "Smith", "Jane", "Smith", "parent"));
	}

	@Test
	@DisplayName("returns 404 when no relations exist")
	void returnsNotFoundWhenNoRelations() throws Exception {
		given(queryUseCase.findRelations(new FindRelationsQuery("Smith", "sibling"))).willReturn(Collections.emptyList());

		mockMvc.perform(get("/v1/familyties/relationships/sibling/lastnames/Smith")
				.accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("returns relations when present")
	void returnsRelationsWhenPresent() throws Exception {
		PersonResult relative = new PersonResult(UUID.randomUUID(), "John", "Smith");
		given(queryUseCase.findRelations(new FindRelationsQuery("Smith", "sibling"))).willReturn(List.of(relative));

		mockMvc.perform(get("/v1/familyties/relationships/sibling/lastnames/Smith")
				.accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].firstName").value("John"))
				.andExpect(jsonPath("$[0].lastName").value("Smith"));

		then(queryUseCase).should().findRelations(new FindRelationsQuery("Smith", "sibling"));
	}
}