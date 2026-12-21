package com.arc_e_tect.examples.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.MalformedRequestException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ApiKeyScope;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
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

@DisplayName("DutchToEnglishRequestTransformer")
class DutchToEnglishRequestTransformerTest {

    private static final String JSON = "application/json";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private DutchToEnglishRequestTransformer transformer;

    @BeforeEach
    void setUp() {
        transformer = new DutchToEnglishRequestTransformer(objectMapper);
    }

    private static ProxiedRequest request(String contentType, String body) {
        ProxiedRequest.Builder builder = ProxiedRequest.builder()
                .method("POST")
                .path("/v1/familyties/persons")
                .body(body == null ? null : body.getBytes(StandardCharsets.UTF_8));
        if (contentType != null) {
            builder.headers(Map.of("Content-Type", List.of(contentType)));
        }
        return builder.build();
    }

    private JsonNode translated(String body) {
        return objectMapper.readTree(transformer.transform(request(JSON, body)).getBody());
    }

    private JsonNode json(String body) {
        return objectMapper.readTree(body);
    }

    @Nested
    @DisplayName("supports()")
    class Supports {

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"application/json", "application/json; charset=UTF-8", "APPLICATION/JSON",
                "application/vnd.familyties+json", "application/merge-patch+json"})
        @DisplayName("a JSON body, application/json or a +json type, whatever its case and parameters")
        void json(String contentType) {
            assertThat(transformer.supports(request(contentType, "{\"voornaam\":\"Jan\"}"))).isTrue();
        }

        @Test
        @DisplayName("finds the Content-Type whatever the spelling of the header's name")
        void headerNameCase() {
            ProxiedRequest request = ProxiedRequest.builder().method("POST").path("/v1/familyties/persons")
                    .headers(Map.of("content-type", List.of(JSON)))
                    .body("{\"voornaam\":\"Jan\"}".getBytes(StandardCharsets.UTF_8)).build();

            assertThat(transformer.supports(request)).isTrue();
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"text/plain", "application/xml", "application/x-www-form-urlencoded",
                "application/json-seq", "multipart/form-data; boundary=x"})
        @DisplayName("not a body of another content type, even when it looks like JSON")
        void otherContent(String contentType) {
            assertThat(transformer.supports(request(contentType, "{\"voornaam\":\"Jan\"}"))).isFalse();
        }

        @Test
        @DisplayName("not a body without a Content-Type")
        void noContentType() {
            assertThat(transformer.supports(request(null, "{\"voornaam\":\"Jan\"}"))).isFalse();
        }

        @Test
        @DisplayName("not a request without a body")
        void noBody() {
            assertThat(transformer.supports(request(JSON, ""))).isFalse();
            assertThat(transformer.supports(request(JSON, null))).isFalse();
        }
    }

    @Nested
    @DisplayName("transform()")
    class Transform {

        @Test
        @DisplayName("translates the fields of a person")
        void person() {
            assertThat(translated("{\"voornaam\":\"Jan\",\"achternaam\":\"Smit\"}"))
                    .isEqualTo(json("{\"firstName\":\"Jan\",\"lastName\":\"Smit\"}"));
        }

        @Test
        @DisplayName("translates the fields of a relationship")
        void relationship() {
            assertThat(translated("{\"vanVoornaam\":\"Jan\",\"vanAchternaam\":\"Smit\",\"naarVoornaam\":\"Piet\","
                    + "\"naarAchternaam\":\"Smit\",\"soort\":\"BROTHER\",\"vanPersoonId\":1,\"naarPersoonId\":2}"))
                    .isEqualTo(json("{\"fromFirstName\":\"Jan\",\"fromLastName\":\"Smit\",\"toFirstName\":\"Piet\","
                            + "\"toLastName\":\"Smit\",\"type\":\"BROTHER\",\"fromPersonId\":1,\"toPersonId\":2}"));
        }

        @Test
        @DisplayName("passes unknown fields, and every value, on unchanged")
        void unknownFieldsAndValues() {
            assertThat(translated("{\"leeftijd\":42,\"voornaam\":\"achternaam\",\"actief\":true,\"notitie\":null}"))
                    .isEqualTo(json("{\"leeftijd\":42,\"firstName\":\"achternaam\",\"actief\":true,\"notitie\":null}"));
        }

        @Test
        @DisplayName("translates nested objects and arrays, at any depth")
        void nested() {
            assertThat(translated("{\"familie\":{\"leden\":[{\"voornaam\":\"Jan\"},[{\"achternaam\":\"Smit\"}],\"tekst\",3]}}"))
                    .isEqualTo(json("{\"familie\":{\"leden\":[{\"firstName\":\"Jan\"},[{\"lastName\":\"Smit\"}],\"tekst\",3]}}"));
        }

        @Test
        @DisplayName("translates a top-level array")
        void topLevelArray() {
            assertThat(translated("[{\"voornaam\":\"Jan\"},{\"achternaam\":\"Smit\"}]"))
                    .isEqualTo(json("[{\"firstName\":\"Jan\"},{\"lastName\":\"Smit\"}]"));
        }

        @Test
        @DisplayName("keeps UTF-8 content intact")
        void utf8() {
            byte[] body = transformer.transform(request(JSON, "{\"voornaam\":\"Zoë\",\"achternaam\":\"Ørsted–Łódź 😀\"}")).getBody();

            assertThat(new String(body, StandardCharsets.UTF_8))
                    .isEqualTo("{\"firstName\":\"Zoë\",\"lastName\":\"Ørsted–Łódź 😀\"}");
        }

        @Test
        @DisplayName("changes only the body")
        void onlyTheBody() {
            ProxiedRequest original = ProxiedRequest.builder()
                    .method("PUT")
                    .path("/v1/familyties/persons/1")
                    .queryString("dryRun=true")
                    .headers(Map.of("Content-Type", List.of(JSON), "Accept", List.of(JSON)))
                    .body("{\"voornaam\":\"Jan\"}".getBytes(StandardCharsets.UTF_8))
                    .apiKeyScope(ApiKeyScope.WRITE)
                    .version("2")
                    .channel("web")
                    .build();

            ProxiedRequest result = transformer.transform(original);

            assertThat(result.getMethod()).isEqualTo("PUT");
            assertThat(result.getPath()).isEqualTo("/v1/familyties/persons/1");
            assertThat(result.getQueryString()).isEqualTo("dryRun=true");
            assertThat(result.getHeaders()).isEqualTo(original.getHeaders());
            assertThat(result.getApiKeyScope()).isEqualTo(ApiKeyScope.WRITE);
            assertThat(result.getVersion()).isEqualTo("2");
            assertThat(result.getChannel()).isEqualTo("web");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"{\"voornaam\":", "not json", "{\"voornaam\":\"Jan\"} trailing"})
        @DisplayName("refuses a body that isn't well-formed JSON with a 400, and logs it, instead of forwarding it untranslated")
        @ExtendWith(OutputCaptureExtension.class)
        void malformed(String body, CapturedOutput output) {
            assertThatThrownBy(() -> transformer.transform(request(JSON, body)))
                    .isInstanceOf(MalformedRequestException.class)
                    .hasMessage("The request body is not well-formed JSON");
            assertThat(output).contains("POST /v1/familyties/persons").contains("not well-formed JSON");
        }
    }
}
