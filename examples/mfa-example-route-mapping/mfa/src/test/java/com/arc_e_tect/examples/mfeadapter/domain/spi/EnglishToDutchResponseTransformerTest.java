package com.arc_e_tect.examples.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("EnglishToDutchResponseTransformer")
class EnglishToDutchResponseTransformerTest {

    private EnglishToDutchResponseTransformer transformer;
    private ObjectMapper objectMapper;
    private ProxiedRequest dummyRequest;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        transformer = new EnglishToDutchResponseTransformer(objectMapper);
        dummyRequest = ProxiedRequest.builder()
                .method("GET")
                .path("/v1/familyties/persons")
                .build();
    }

    // -------------------------------------------------------------------------
    // supports()
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("supports() returns false for empty body (HTTP 204 pattern)")
    void supports_emptyBody_returnsFalse() {
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(204)
                .body(new byte[0])
                .build();

        assertThat(transformer.supports(response)).isFalse();
    }

    @Test
    @DisplayName("supports() returns false for null body")
    void supports_nullBody_returnsFalse() {
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(204)
                .body(null)
                .build();

        assertThat(transformer.supports(response)).isFalse();
    }

    @Test
    @DisplayName("supports() returns true for non-empty body")
    void supports_nonEmptyBody_returnsTrue() {
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(200)
                .body("{\"firstName\":\"Jan\"}".getBytes(StandardCharsets.UTF_8))
                .build();

        assertThat(transformer.supports(response)).isTrue();
    }

    @Test
    @DisplayName("supports() returns false for problem details, so they reach the MFE unchanged")
    void supports_problemDetails_returnsFalse() {
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(404)
                .headers(Map.of("Content-Type", List.of("application/problem+json")))
                .body("{\"title\":\"Not Found\",\"status\":404}"
                        .getBytes(StandardCharsets.UTF_8))
                .build();

        assertThat(transformer.supports(response)).isFalse();
    }

    @Test
    @DisplayName("supports() recognises problem details whatever the case of the header name, and with parameters")
    void supports_problemDetailsLowerCaseHeaderWithCharset_returnsFalse() {
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(409)
                .headers(Map.of("content-type", List.of("application/problem+json;charset=UTF-8")))
                .body("{\"title\":\"Conflict\",\"status\":409}"
                        .getBytes(StandardCharsets.UTF_8))
                .build();

        assertThat(transformer.supports(response)).isFalse();
    }

    @Test
    @DisplayName("supports() returns true for a JSON body with another content type than problem details")
    void supports_jsonContentType_returnsTrue() {
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(200)
                .headers(Map.of("Content-Type", List.of("application/json")))
                .body("{\"firstName\":\"Jan\"}".getBytes(StandardCharsets.UTF_8))
                .build();

        assertThat(transformer.supports(response)).isTrue();
    }

    @Test
    @DisplayName("supports() looks for problem details only in the Content-Type header")
    void supports_problemDetailsInAnotherHeader_returnsTrue() {
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(200)
                .headers(Map.of(
                        "Content-Type", List.of("application/json"),
                        "X-Original-Content-Type", List.of("application/problem+json")))
                .body("{\"firstName\":\"Jan\"}".getBytes(StandardCharsets.UTF_8))
                .build();

        assertThat(transformer.supports(response)).isTrue();
    }

    // -------------------------------------------------------------------------
    // transform() — person response (object)
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("transform() translates firstName and lastName to voornaam and achternaam")
    void transform_personResponse_renamesEnglishFieldsToDutch() throws Exception {
        String english = "{\"firstName\":\"Jan\",\"lastName\":\"Smit\"}";
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(200)
                .body(english.getBytes(StandardCharsets.UTF_8))
                .build();

        ProxiedResponse result = transformer.transform(response, dummyRequest);

        @SuppressWarnings("unchecked")
        var body = objectMapper.readValue(result.getBody(), Map.class);
        assertThat(body)
                .containsEntry("voornaam", "Jan")
                .containsEntry("achternaam", "Smit")
                .doesNotContainKey("firstName")
                .doesNotContainKey("lastName");
    }

    // -------------------------------------------------------------------------
    // transform() — relationship response
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("transform() translates the person ids and the type of a relationship response")
    void transform_relationshipResponse_renamesPersonIdsAndType() throws Exception {
        String english = "{\"id\":\"44444444-4444-4444-4444-444444444444\"," +
                         "\"fromPersonId\":\"11111111-1111-1111-1111-111111111111\"," +
                         "\"toPersonId\":\"22222222-2222-2222-2222-222222222222\"," +
                         "\"type\":\"parent\"}";
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(201)
                .body(english.getBytes(StandardCharsets.UTF_8))
                .build();

        ProxiedResponse result = transformer.transform(response, dummyRequest);

        @SuppressWarnings("unchecked")
        Map<String, Object> body = objectMapper.readValue(result.getBody(), Map.class);
        assertThat(body)
                .containsOnlyKeys("id", "vanPersoonId", "naarPersoonId", "soort")
                .containsEntry("id", "44444444-4444-4444-4444-444444444444")
                .containsEntry("vanPersoonId", "11111111-1111-1111-1111-111111111111")
                .containsEntry("naarPersoonId", "22222222-2222-2222-2222-222222222222")
                .containsEntry("soort", "parent");
    }

    // -------------------------------------------------------------------------
    // transform() — nested objects
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("transform() translates the fields of nested objects recursively")
    void transform_nestedObject_renamesNestedFields() throws Exception {
        String english = "{\"lastName\":\"Smit\"," +
                         "\"contact\":{\"firstName\":\"Jan\",\"lastName\":\"Smit\"}}";
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(200)
                .body(english.getBytes(StandardCharsets.UTF_8))
                .build();

        ProxiedResponse result = transformer.transform(response, dummyRequest);

        @SuppressWarnings("unchecked")
        Map<String, Object> body = objectMapper.readValue(result.getBody(), Map.class);
        assertThat(body)
                .containsEntry("achternaam", "Smit")
                .containsKey("contact");

        @SuppressWarnings("unchecked")
        Map<String, Object> contact = (Map<String, Object>) body.get("contact");
        assertThat(contact)
                .containsOnlyKeys("voornaam", "achternaam")
                .containsEntry("voornaam", "Jan")
                .containsEntry("achternaam", "Smit");
    }

    // -------------------------------------------------------------------------
    // transform() — JSON array response
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("transform() translates all items in a JSON array response")
    void transform_arrayResponse_renamesFieldsInAllItems() throws Exception {
        String english = "[{\"firstName\":\"Jan\",\"lastName\":\"Smit\"}," +
                         "{\"firstName\":\"Piet\",\"lastName\":\"Bakker\"}]";
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(200)
                .body(english.getBytes(StandardCharsets.UTF_8))
                .build();

        ProxiedResponse result = transformer.transform(response, dummyRequest);

        List<Map<String, Object>> body = objectMapper.readValue(
                result.getBody(), new TypeReference<List<Map<String, Object>>>() {});
        assertThat(body).hasSize(2);
        assertThat(body.get(0))
                .containsEntry("voornaam", "Jan")
                .containsEntry("achternaam", "Smit");
        assertThat(body.get(1))
                .containsEntry("voornaam", "Piet")
                .containsEntry("achternaam", "Bakker");
    }

    // -------------------------------------------------------------------------
    // transform() — map with a list field value (renameKeys List branch)
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("transform() translates fields inside a list that is a value within a map")
    void transform_mapWithListFieldValue_renamesFieldsInsideList() throws Exception {
        // A map where one field value is itself a list — exercises the
        // else-if (value instanceof List) branch inside renameKeys(). Both the
        // Map-item branch (lines inside the if) and the non-Map-item (primitive)
        // branch (the else) are exercised.
        String english = "{\"persons\":[{\"firstName\":\"Jan\",\"lastName\":\"Smit\"},\"literal\"]," +
                         "\"type\":\"family\"}";
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(200)
                .body(english.getBytes(StandardCharsets.UTF_8))
                .build();

        ProxiedResponse result = transformer.transform(response, dummyRequest);

        @SuppressWarnings("unchecked")
        Map<String, Object> body = objectMapper.readValue(result.getBody(), Map.class);
        @SuppressWarnings("unchecked")
        List<Object> persons = (List<Object>) body.get("persons");
        assertThat(persons).hasSize(2);
        @SuppressWarnings("unchecked")
        Map<String, Object> first = (Map<String, Object>) persons.get(0);
        assertThat(first)
                .containsEntry("voornaam", "Jan")
                .containsEntry("achternaam", "Smit")
                .doesNotContainKey("firstName");
        // Non-Map item passes through unchanged
        assertThat(persons.get(1)).isEqualTo("literal");
    }

    // -------------------------------------------------------------------------
    // transform() — non-JSON body (graceful degradation)
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("transform() returns original response when body is not valid JSON")
    void transform_nonJsonBody_returnsOriginalResponse() {
        byte[] nonJson = "not-json".getBytes(StandardCharsets.UTF_8);
        ProxiedResponse response = ProxiedResponse.builder()
                .statusCode(200)
                .body(nonJson)
                .build();

        ProxiedResponse result = transformer.transform(response, dummyRequest);

        assertThat(result.getBody()).isEqualTo(nonJson);
    }
}
