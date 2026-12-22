package com.arc_e_tect.examples.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("EnglishToDutchResponseTransformer")
class EnglishToDutchResponseTransformerTest {

    private static final String JSON = "application/json";
    private static final ProxiedRequest ORIGINAL_REQUEST = ProxiedRequest.builder()
            .method("GET").path("/v1/familyties/lastnames/Smith").build();

    private final ObjectMapper objectMapper = new ObjectMapper();
    private EnglishToDutchResponseTransformer transformer;

    @BeforeEach
    void setUp() {
        transformer = new EnglishToDutchResponseTransformer(objectMapper);
    }

    private static ProxiedResponse response(String contentType, String body) {
        ProxiedResponse.Builder builder = ProxiedResponse.builder()
                .statusCode(200)
                .body(body == null ? null : body.getBytes(StandardCharsets.UTF_8));
        if (contentType != null) {
            builder.headers(Map.of("Content-Type", List.of(contentType)));
        }
        return builder.build();
    }

    private JsonNode translated(String body) {
        return objectMapper.readTree(transformer.transform(response(JSON, body), ORIGINAL_REQUEST).getBody());
    }

    private JsonNode json(String body) {
        return objectMapper.readTree(body);
    }

    @Nested
    @DisplayName("supports()")
    class Supports {

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"application/json", "application/json;charset=UTF-8", "Application/Json",
                "application/vnd.familyties+json", "application/hal+json"})
        @DisplayName("a JSON body, application/json or a +json type, whatever its case and parameters")
        void json(String contentType) {
            assertThat(transformer.supports(response(contentType, "{\"firstName\":\"Jan\"}"))).isTrue();
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"application/problem+json", "application/problem+json;charset=UTF-8",
                "APPLICATION/PROBLEM+JSON"})
        @DisplayName("not problem details, so they reach the MFE unchanged")
        void problemDetails(String contentType) {
            assertThat(transformer.supports(response(contentType, "{\"title\":\"Not Found\",\"status\":404}"))).isFalse();
        }

        @Test
        @DisplayName("finds the Content-Type whatever the spelling of the header's name, and only there")
        void onlyTheContentType() {
            ProxiedResponse response = ProxiedResponse.builder()
                    .statusCode(200)
                    .headers(Map.of(
                            "content-type", List.of(JSON),
                            "X-Original-Content-Type", List.of("application/problem+json")))
                    .body("{\"firstName\":\"Jan\"}".getBytes(StandardCharsets.UTF_8))
                    .build();

            assertThat(transformer.supports(response)).isTrue();
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"text/plain", "text/html; charset=UTF-8", "application/octet-stream",
                "application/json-seq", "application/jsonx"})
        @DisplayName("not a body of another content type, even when it looks like JSON")
        void otherContent(String contentType) {
            assertThat(transformer.supports(response(contentType, "{\"firstName\":\"Jan\"}"))).isFalse();
        }

        @Test
        @DisplayName("not a body without a Content-Type")
        void noContentType() {
            assertThat(transformer.supports(response(null, "{\"firstName\":\"Jan\"}"))).isFalse();
        }

        @Test
        @DisplayName("not a response without a body, such as a 204")
        void noBody() {
            assertThat(transformer.supports(response(JSON, ""))).isFalse();
            assertThat(transformer.supports(response(JSON, null))).isFalse();
        }
    }

    @Nested
    @DisplayName("transform()")
    class Transform {

        @Test
        @DisplayName("translates the fields of a person")
        void person() {
            assertThat(translated("{\"id\":1,\"firstName\":\"Jan\",\"lastName\":\"Smit\"}"))
                    .isEqualTo(json("{\"id\":1,\"voornaam\":\"Jan\",\"achternaam\":\"Smit\"}"));
        }

        @Test
        @DisplayName("translates the fields of a relationship")
        void relationship() {
            assertThat(translated("{\"fromFirstName\":\"Jan\",\"fromLastName\":\"Smit\",\"toFirstName\":\"Piet\","
                    + "\"toLastName\":\"Smit\",\"type\":\"BROTHER\",\"fromPersonId\":1,\"toPersonId\":2}"))
                    .isEqualTo(json("{\"vanVoornaam\":\"Jan\",\"vanAchternaam\":\"Smit\",\"naarVoornaam\":\"Piet\","
                            + "\"naarAchternaam\":\"Smit\",\"soort\":\"BROTHER\",\"vanPersoonId\":1,\"naarPersoonId\":2}"));
        }

        @Test
        @DisplayName("passes unknown fields, and every value, on unchanged")
        void unknownFieldsAndValues() {
            assertThat(translated("{\"age\":42,\"firstName\":\"lastName\",\"active\":false,\"note\":null}"))
                    .isEqualTo(json("{\"age\":42,\"voornaam\":\"lastName\",\"active\":false,\"note\":null}"));
        }

        @Test
        @DisplayName("translates nested objects and arrays, at any depth")
        void nested() {
            assertThat(translated("{\"family\":{\"members\":[{\"firstName\":\"Jan\"},[{\"lastName\":\"Smit\"}],\"text\",3]}}"))
                    .isEqualTo(json("{\"family\":{\"members\":[{\"voornaam\":\"Jan\"},[{\"achternaam\":\"Smit\"}],\"text\",3]}}"));
        }

        @Test
        @DisplayName("translates a top-level array, also when it starts with whitespace")
        void topLevelArray() {
            assertThat(translated(" \n[{\"firstName\":\"Jan\"},{\"lastName\":\"Smit\"}]"))
                    .isEqualTo(json("[{\"voornaam\":\"Jan\"},{\"achternaam\":\"Smit\"}]"));
        }

        @Test
        @DisplayName("keeps UTF-8 content intact")
        void utf8() {
            byte[] body = transformer.transform(
                    response(JSON, "{\"firstName\":\"Zoë\",\"lastName\":\"Ørsted–Łódź 😀\"}"), ORIGINAL_REQUEST).getBody();

            assertThat(new String(body, StandardCharsets.UTF_8))
                    .isEqualTo("{\"voornaam\":\"Zoë\",\"achternaam\":\"Ørsted–Łódź 😀\"}");
        }

        @Test
        @DisplayName("keeps the status and the headers")
        void statusAndHeaders() {
            ProxiedResponse original = ProxiedResponse.builder()
                    .statusCode(201)
                    .headers(Map.of("Content-Type", List.of(JSON), "Location", List.of("/v1/familyties/persons/1")))
                    .body("{\"firstName\":\"Jan\"}".getBytes(StandardCharsets.UTF_8))
                    .build();

            ProxiedResponse result = transformer.transform(original, ORIGINAL_REQUEST);

            assertThat(result.getStatusCode()).isEqualTo(201);
            assertThat(result.getHeaders()).isEqualTo(original.getHeaders());
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"{\"firstName\":", "<html>Bad gateway</html>", "[{\"firstName\":\"Jan\"}] trailing"})
        @DisplayName("answers a body that isn't well-formed JSON with a 502, and logs it, instead of passing it on untranslated")
        @ExtendWith(OutputCaptureExtension.class)
        void malformed(String body, CapturedOutput output) {
            assertThatThrownBy(() -> transformer.transform(response(JSON, body), ORIGINAL_REQUEST))
                    .isInstanceOf(BadUpstreamResponseException.class)
                    .hasMessage("The microservice returned an unusable response");
            assertThat(output).contains("GET /v1/familyties/lastnames/Smith").contains("not well-formed JSON");
        }
    }
}
