package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.ProblemDetailJacksonMixin;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;

/**
 * Writes RFC 9457 problem details ({@code application/problem+json}) straight to
 * the response, for the answers the framework gives before a request reaches a
 * controller: those of its servlet filters and of its security chain.
 *
 * <p>The problem is serialised as Spring MVC serialises one, with the extension
 * members at the top level and without empty members.
 */
public final class ProblemDetailWriter {

    private static final JsonMapper JSON = JsonMapper.builder()
            .addMixIn(ProblemDetail.class, ProblemDetailJacksonMixin.class)
            .build();

    private ProblemDetailWriter() {
    }

    /**
     * Answers the request with a problem of the given status and detail, and the
     * request path as its instance.
     */
    public static void write(HttpServletRequest request, HttpServletResponse response,
                             HttpStatus status, String detail) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setInstance(URI.create(request.getRequestURI()));
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        JSON.writeValue(response.getOutputStream(), problem);
    }
}
