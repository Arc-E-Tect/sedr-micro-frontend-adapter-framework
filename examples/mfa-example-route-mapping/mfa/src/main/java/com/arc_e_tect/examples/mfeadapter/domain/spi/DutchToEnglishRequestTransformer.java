package com.arc_e_tect.examples.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.MalformedRequestException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestTransformer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * {@link RequestTransformer} that renames the Dutch field names of the MFE's JSON request body
 * to the English ones of the Family Ties microservice, such as {@code voornaam} to
 * {@code firstName}; {@link JsonFieldNames} holds the table.
 *
 * <p>It applies to a request with a body whose {@code Content-Type} is {@code application/json}
 * or a {@code +json} type, and renames fields in objects and arrays at any depth.
 * A body that isn't well-formed JSON is refused with {@code 400} and logged: forwarded
 * untranslated, it would hide the mismatch from the MFE.
 */
public class DutchToEnglishRequestTransformer implements RequestTransformer {

    private static final Logger log = LoggerFactory.getLogger(DutchToEnglishRequestTransformer.class);

    private final ObjectMapper objectMapper;

    /** @param objectMapper the application's {@code ObjectMapper}, which Spring Boot provides */
    public DutchToEnglishRequestTransformer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(ProxiedRequest request) {
        return request.getBody().length > 0 && JsonFieldNames.isJson(JsonFieldNames.mediaType(request.getHeaders()));
    }

    @Override
    public ProxiedRequest transform(ProxiedRequest request) {
        byte[] body;
        try {
            body = JsonFieldNames.TO_ENGLISH.rename(objectMapper, request.getBody());
        } catch (JacksonException e) {
            log.warn("The request body of {} {} is not well-formed JSON: {}",
                    request.getMethod(), request.getPath(), e.getOriginalMessage());
            throw new MalformedRequestException("The request body is not well-formed JSON", e);
        }
        return ProxiedRequest.builder()
                .method(request.getMethod())
                .path(request.getPath())
                .queryString(request.getQueryString())
                .headers(request.getHeaders())
                .body(body)
                .apiKeyScope(request.getApiKeyScope())
                .version(request.getVersion())
                .channel(request.getChannel())
                .build();
    }
}
