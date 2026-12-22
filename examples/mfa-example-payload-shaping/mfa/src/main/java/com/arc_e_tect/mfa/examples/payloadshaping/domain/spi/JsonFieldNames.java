package com.arc_e_tect.mfa.examples.payloadshaping.domain.spi;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Renames the field names of a JSON body between the MFE's Dutch and the microservice's
 * English, from a single table, in objects and arrays at any depth.
 * Values are never changed, and a field the table doesn't name keeps its name.
 *
 * <p>Only a body whose {@code Content-Type} is {@code application/json} or a {@code +json}
 * type is JSON; any other body is left alone.
 */
final class JsonFieldNames {

    private static final Map<String, String> ENGLISH_TO_DUTCH = Map.of(
            "firstName",     "voornaam",
            "lastName",      "achternaam",
            "fromFirstName", "vanVoornaam",
            "fromLastName",  "vanAchternaam",
            "toFirstName",   "naarVoornaam",
            "toLastName",    "naarAchternaam",
            "type",          "soort",
            "fromPersonId",  "vanPersoonId",
            "toPersonId",    "naarPersoonId"
    );

    /** From the microservice's English to the MFE's Dutch. */
    static final JsonFieldNames TO_DUTCH = new JsonFieldNames(ENGLISH_TO_DUTCH);

    /** From the MFE's Dutch to the microservice's English. */
    static final JsonFieldNames TO_ENGLISH = new JsonFieldNames(ENGLISH_TO_DUTCH.entrySet().stream()
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getValue, Map.Entry::getKey)));

    private final Map<String, String> names;

    private JsonFieldNames(Map<String, String> names) {
        this.names = names;
    }

    /**
     * @param headers the message's headers
     * @return the media type of its {@code Content-Type}, in lower case and without parameters;
     *         empty when it has none
     */
    static String mediaType(Map<String, List<String>> headers) {
        List<String> contentType = headers.getOrDefault("Content-Type", List.of());
        return contentType.isEmpty() ? ""
                : contentType.getFirst().split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
    }

    /**
     * @param mediaType a media type, as {@link #mediaType} returns it
     * @return whether it is JSON: {@code application/json}, or a type with the {@code +json} suffix (RFC 6839)
     */
    static boolean isJson(String mediaType) {
        return mediaType.equals("application/json") || mediaType.endsWith("+json");
    }

    /**
     * @param objectMapper the application's {@code ObjectMapper}
     * @param body         a JSON body, in UTF-8 or another encoding JSON allows
     * @return the body with its field names renamed, in UTF-8
     * @throws JacksonException when the body isn't one well-formed JSON value
     */
    byte[] rename(ObjectMapper objectMapper, byte[] body) {
        JsonNode json = objectMapper.readerFor(JsonNode.class)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .readValue(body);
        return objectMapper.writeValueAsBytes(rename(objectMapper, json));
    }

    private JsonNode rename(ObjectMapper objectMapper, JsonNode node) {
        if (node.isObject()) {
            ObjectNode renamed = objectMapper.createObjectNode();
            node.properties().forEach(field ->
                    renamed.set(names.getOrDefault(field.getKey(), field.getKey()), rename(objectMapper, field.getValue())));
            return renamed;
        }
        if (node.isArray()) {
            ArrayNode renamed = objectMapper.createArrayNode();
            node.forEach(item -> renamed.add(rename(objectMapper, item)));
            return renamed;
        }
        return node;
    }
}
