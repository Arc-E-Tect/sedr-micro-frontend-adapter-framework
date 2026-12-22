package com.arc_e_tect.examples.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.BadUpstreamResponseException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.ResponseTransformer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * {@link ResponseTransformer} that renames the English field names of the Family Ties
 * microservice's JSON response body to the Dutch ones the MFE expects, such as
 * {@code firstName} to {@code voornaam}; {@link JsonFieldNames} holds the table.
 *
 * <p>It applies to a response with a body whose {@code Content-Type} is {@code application/json}
 * or a {@code +json} type, and renames fields in objects and arrays at any depth.
 * Problem details ({@code application/problem+json}, RFC 9457) reach the MFE unchanged:
 * renaming their members, such as {@code type}, would make them something else.
 * A body that isn't well-formed JSON is answered with {@code 502} and logged: passed on
 * untranslated, it would hide the mismatch from the MFE.
 */
public class EnglishToDutchResponseTransformer implements ResponseTransformer {

    private static final Logger log = LoggerFactory.getLogger(EnglishToDutchResponseTransformer.class);
    private static final String PROBLEM_DETAILS = "application/problem+json";

    private final ObjectMapper objectMapper;

    /** @param objectMapper the application's {@code ObjectMapper}, which Spring Boot provides */
    public EnglishToDutchResponseTransformer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(ProxiedResponse response) {
        String mediaType = JsonFieldNames.mediaType(response.getHeaders());
        return response.getBody().length > 0 && JsonFieldNames.isJson(mediaType) && !mediaType.equals(PROBLEM_DETAILS);
    }

    @Override
    public ProxiedResponse transform(ProxiedResponse response, ProxiedRequest originalRequest) {
        byte[] body;
        try {
            body = JsonFieldNames.TO_DUTCH.rename(objectMapper, response.getBody());
        } catch (JacksonException e) {
            log.warn("The microservice's response to {} {} is not well-formed JSON: {}",
                    originalRequest.getMethod(), originalRequest.getPath(), e.getOriginalMessage());
            throw new BadUpstreamResponseException("microservice", e);
        }
        return ProxiedResponse.builder()
                .statusCode(response.getStatusCode())
                .headers(response.getHeaders())
                .body(body)
                .build();
    }
}
