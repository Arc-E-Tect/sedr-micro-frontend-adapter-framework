package com.arc_e_tect.book.sedr.familyties.application;

import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.FamilyController;
import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.RelationshipController;
import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.RestExceptionHandler;
import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.request.PersonRequest;
import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.request.RelationshipRequest;
import com.arc_e_tect.book.sedr.familyties.application.common.ConflictException;
import com.arc_e_tect.book.sedr.familyties.application.common.NotFoundException;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.FamilyQueryUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.PersonCommandUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.RelationshipCommandUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.RelationshipQueryUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.restdocs.RestDocumentationContextProvider;
import org.springframework.restdocs.RestDocumentationExtension;
import org.springframework.restdocs.payload.FieldDescriptor;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddPersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindFamilyMembersQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.PersonResult;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.RelationshipResult;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddRelationshipCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.DeletePersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindRelationsQuery;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.restdocs.headers.HeaderDocumentation.headerWithName;
import static org.springframework.restdocs.headers.HeaderDocumentation.responseHeaders;
import static org.springframework.restdocs.mockmvc.MockMvcRestDocumentation.document;
import static org.springframework.restdocs.mockmvc.MockMvcRestDocumentation.documentationConfiguration;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.*;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.*;
import static org.springframework.restdocs.payload.PayloadDocumentation.*;
import static org.springframework.restdocs.request.RequestDocumentation.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith({RestDocumentationExtension.class, MockitoExtension.class})
class FamilyContractTest {

    private static final UUID JOHN_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID JANE_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID RELATIONSHIP_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Mock
    private PersonCommandUseCase personCommandUseCase;

    @Mock
    private FamilyQueryUseCase familyQueryUseCase;

    @Mock
    private RelationshipCommandUseCase relationshipCommandUseCase;

    @Mock
    private RelationshipQueryUseCase relationshipQueryUseCase;

    private MockMvc mockMvc;
    private JsonMapper jsonMapper;

    @BeforeEach
    void setup(RestDocumentationContextProvider restDocumentation) {
    jsonMapper = new JsonMapper();

    mockMvc = MockMvcBuilders.standaloneSetup(
            new FamilyController(personCommandUseCase, familyQueryUseCase),
            new RelationshipController(relationshipCommandUseCase, relationshipQueryUseCase))
        .setControllerAdvice(new RestExceptionHandler())
        // The default converter serialises problem details as Spring MVC does in the application
        .setMessageConverters(new JacksonJsonHttpMessageConverter())
        .apply(documentationConfiguration(restDocumentation))
        .build();
    }

    @Test
    void documentsAddPerson() throws Exception {
    PersonResult created = new PersonResult(JOHN_ID, "John", "Doe");
    given(personCommandUseCase.addPerson(new AddPersonCommand("John", "Doe"))).willReturn(created);

    mockMvc.perform(post("/v1/familyties")
            .contentType(APPLICATION_JSON)
            .content(json(personRequest("John", "Doe"))))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", "/v1/familyties/Doe"))
        .andExpect(jsonPath("$.id").value(JOHN_ID.toString()))
        .andExpect(jsonPath("$.firstName").value("John"))
        .andExpect(jsonPath("$.lastName").value("Doe"))
        .andDo(document("familyties-add-person",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
            requestFields(
                fieldWithPath("firstName").description("First name of the person"),
                fieldWithPath("lastName").description("Last name of the person")
            ),
            responseHeaders(headerWithName("Location").description("Location of the created person")),
            responseFields(
                fieldWithPath("id").description("Generated person identifier"),
                fieldWithPath("firstName").description("First name"),
                fieldWithPath("lastName").description("Last name")
            )));
    }

    @Test
    void documentsAddPersonConflict() throws Exception {
    given(personCommandUseCase.addPerson(new AddPersonCommand("Jane", "Doe"))).willThrow(new ConflictException("Person already exists"));

    mockMvc.perform(post("/v1/familyties")
            .contentType(APPLICATION_JSON)
            .content(json(personRequest("Jane", "Doe"))))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value("Person already exists"))
        .andDo(document("familyties-add-person-conflict",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
            requestFields(
                fieldWithPath("firstName").description("First name of the person"),
                fieldWithPath("lastName").description("Last name of the person")
            ),
            responseFields(problemDetailFields())));
    }

    @Test
    void documentsGetFamilyMembers() throws Exception {
    PersonResult john = new PersonResult(JOHN_ID, "John", "Smith");
    PersonResult jane = new PersonResult(JANE_ID, "Jane", "Smith");
    given(familyQueryUseCase.getFamilyMembers(new FindFamilyMembersQuery("Smith", 1, 5))).willReturn(List.of(john, jane));

    mockMvc.perform(get("/v1/familyties/lastnames/{lastName}", "Smith")
            .param("page", "1")
            .param("size", "5"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(JOHN_ID.toString()))
        .andExpect(jsonPath("$[1].id").value(JANE_ID.toString()))
        .andDo(document("familyties-get-family-members",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
            pathParameters(parameterWithName("lastName").description("Family last name to search")),
            queryParameters(
                parameterWithName("page").description("Zero-based page index").optional(),
                parameterWithName("size").description("Page size (1-50)").optional()
            ),
            responseFields(
                fieldWithPath("[].id").description("Person identifier"),
                fieldWithPath("[].firstName").description("First name"),
                fieldWithPath("[].lastName").description("Last name")
            )));
    }

    @Test
    void documentsGetFamilyMembersNotFound() throws Exception {
    given(familyQueryUseCase.getFamilyMembers(new FindFamilyMembersQuery("Unknown", 0, 10))).willReturn(Collections.emptyList());

    mockMvc.perform(get("/v1/familyties/lastnames/{lastName}", "Unknown"))
        .andExpect(status().isNotFound())
        .andDo(document("familyties-get-family-members-not-found",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
            pathParameters(parameterWithName("lastName").description("Family last name to search")),
            queryParameters(
                parameterWithName("page").description("Zero-based page index").optional(),
                parameterWithName("size").description("Page size (1-50)").optional()
            ),
            responseFields(problemDetailFields())));
    }

    @Test
    void documentsDeletePerson() throws Exception {
        mockMvc.perform(delete("/v1/familyties/lastnames/{lastName}", "Doe")
            .queryParam("firstname", "Jane"))
        .andExpect(status().isNoContent())
        .andDo(document("familyties-delete-person",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
                        pathParameters(parameterWithName("lastName").description("Last name of the person")),
                        queryParameters(parameterWithName("firstname").description("First name of the person"))));
    }

    @Test
    void documentsDeletePersonNotFound() throws Exception {
    doThrow(new NotFoundException("Person not found"))
        .when(personCommandUseCase).deletePerson(new DeletePersonCommand("Jake", "Doe"));

        mockMvc.perform(delete("/v1/familyties/lastnames/{lastName}", "Doe")
            .queryParam("firstname", "Jake"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.detail").value("Person not found"))
        .andDo(document("familyties-delete-person-not-found",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
                        pathParameters(parameterWithName("lastName").description("Last name of the person")),
                        queryParameters(parameterWithName("firstname").description("First name of the person")),
            responseFields(problemDetailFields())));
    }

    @Test
    void documentsAddRelationship() throws Exception {
    RelationshipResult relationship = new RelationshipResult(RELATIONSHIP_ID, JOHN_ID, JANE_ID, "SPOUSE");
    given(relationshipCommandUseCase.addRelationship(new AddRelationshipCommand("John", "Doe", "Jane", "Doe", "spouse")))
        .willReturn(relationship);

    mockMvc.perform(post("/v1/familyties/relationships")
            .contentType(APPLICATION_JSON)
            .content(json(relationshipRequest("John", "Doe", "Jane", "Doe", "spouse"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(RELATIONSHIP_ID.toString()))
        .andExpect(jsonPath("$.type").value("spouse"))
        .andDo(document("relationships-add",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
            requestFields(
                fieldWithPath("fromFirstName").description("First name of the originating person"),
                fieldWithPath("fromLastName").description("Last name of the originating person"),
                fieldWithPath("toFirstName").description("First name of the related person"),
                fieldWithPath("toLastName").description("Last name of the related person"),
                fieldWithPath("type").description("Relationship type")
            ),
            responseFields(
                fieldWithPath("id").description("Relationship identifier"),
                fieldWithPath("fromPersonId").description("Origin person identifier"),
                fieldWithPath("toPersonId").description("Related person identifier"),
                fieldWithPath("type").description("Relationship type")
            )));
    }

    @Test
    void documentsAddRelationshipConflict() throws Exception {
    given(relationshipCommandUseCase.addRelationship(new AddRelationshipCommand("John", "Doe", "Jane", "Doe", "spouse")))
        .willThrow(new ConflictException("Relationship violates constraints"));

    mockMvc.perform(post("/v1/familyties/relationships")
            .contentType(APPLICATION_JSON)
            .content(json(relationshipRequest("John", "Doe", "Jane", "Doe", "spouse"))))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value("Relationship violates constraints"))
        .andDo(document("relationships-add-conflict",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
            requestFields(
                fieldWithPath("fromFirstName").description("First name of the originating person"),
                fieldWithPath("fromLastName").description("Last name of the originating person"),
                fieldWithPath("toFirstName").description("First name of the related person"),
                fieldWithPath("toLastName").description("Last name of the related person"),
                fieldWithPath("type").description("Relationship type")
            ),
            responseFields(problemDetailFields())));
    }

    @Test
    void documentsGetRelationsByType() throws Exception {
    PersonResult spouse = new PersonResult(JANE_ID, "Jane", "Smith");
    given(relationshipQueryUseCase.findRelations(new FindRelationsQuery("Smith", "spouse"))).willReturn(List.of(spouse));

    mockMvc.perform(get("/v1/familyties/relationships/{type}/lastnames/{lastName}", "spouse", "Smith"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(JANE_ID.toString()))
        .andDo(document("relationships-get-by-type",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
            pathParameters(
                parameterWithName("type").description("Relationship type to query"),
                parameterWithName("lastName").description("Last name for the related family")
            ),
            responseFields(
                fieldWithPath("[].id").description("Person identifier"),
                fieldWithPath("[].firstName").description("First name"),
                fieldWithPath("[].lastName").description("Last name")
            )));
    }

    @Test
    void documentsGetRelationsByTypeNotFound() throws Exception {
    given(relationshipQueryUseCase.findRelations(new FindRelationsQuery("Unknown", "spouse"))).willReturn(Collections.emptyList());

    mockMvc.perform(get("/v1/familyties/relationships/{type}/lastnames/{lastName}", "spouse", "Unknown"))
        .andExpect(status().isNotFound())
        .andDo(document("relationships-get-by-type-not-found",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
            pathParameters(
                parameterWithName("type").description("Relationship type to query"),
                parameterWithName("lastName").description("Last name for the related family")
            ),
            responseFields(problemDetailFields())));
    }

    @Test
    void documentsAddPersonSqlInjectionFirstName() throws Exception {
    mockMvc.perform(post("/v1/familyties")
            .contentType(APPLICATION_JSON)
            .content(json(personRequest("'; DROP TABLE persons; --", "Smith"))))
        .andExpect(status().isBadRequest())
        .andDo(document("familyties-add-person-sql-injection-firstname",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
            requestFields(
                fieldWithPath("firstName").description("First name with SQL injection attempt"),
                fieldWithPath("lastName").description("Last name of the person")
            ),
            responseFields(problemDetailFields())));
    }

    @Test
    void documentsAddPersonSqlInjectionLastName() throws Exception {
    mockMvc.perform(post("/v1/familyties")
            .contentType(APPLICATION_JSON)
            .content(json(personRequest("John", "' OR '1'='1"))))
        .andExpect(status().isBadRequest())
        .andDo(document("familyties-add-person-sql-injection-lastname",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
            requestFields(
                fieldWithPath("firstName").description("First name of the person"),
                fieldWithPath("lastName").description("Last name with SQL injection attempt")
            ),
            responseFields(problemDetailFields())));
    }

    @Test
    void documentsAddRelationshipSqlInjectionType() throws Exception {
    mockMvc.perform(post("/v1/familyties/relationships")
            .contentType(APPLICATION_JSON)
            .content(json(relationshipRequest("John", "Smith", "Jane", "Smith", "parent'; DROP TABLE relationships; --"))))
        .andExpect(status().isBadRequest())
        .andDo(document("relationships-add-sql-injection-type",
            preprocessRequest(prettyPrint()),
            preprocessResponse(prettyPrint()),
            requestFields(
                fieldWithPath("fromFirstName").description("First name of the source person"),
                fieldWithPath("fromLastName").description("Last name of the source person"),
                fieldWithPath("toFirstName").description("First name of the target person"),
                fieldWithPath("toLastName").description("Last name of the target person"),
                fieldWithPath("type").description("Relationship type with SQL injection attempt")
            ),
            responseFields(problemDetailFields())));
    }

    private PersonRequest personRequest(String firstName, String lastName) {
    PersonRequest request = new PersonRequest();
    request.setFirstName(firstName);
    request.setLastName(lastName);
    return request;
    }

    private RelationshipRequest relationshipRequest(String fromFirst, String fromLast, String toFirst, String toLast, String type) {
    RelationshipRequest request = new RelationshipRequest();
    request.setFromFirstName(fromFirst);
    request.setFromLastName(fromLast);
    request.setToFirstName(toFirst);
    request.setToLastName(toLast);
    request.setType(type);
    return request;
    }

    // RFC 9457 problem details; no type member means about:blank
    private FieldDescriptor[] problemDetailFields() {
    return new FieldDescriptor[]{
        fieldWithPath("title").description("Phrase of the HTTP status"),
        fieldWithPath("status").description("HTTP status code"),
        fieldWithPath("detail").description("What went wrong with this request"),
        fieldWithPath("instance").description("Path of the request"),
        fieldWithPath("errors").type(JsonFieldType.ARRAY).description("Validation errors, one per error").optional(),
        fieldWithPath("errors[].detail").type(JsonFieldType.STRING).description("What is wrong").optional(),
        fieldWithPath("errors[].pointer").type(JsonFieldType.STRING).description("JSON pointer to the rejected field of the request body").optional()
    };
    }

    private String json(Object value) {
    return jsonMapper.writeValueAsString(value);
    }
}
