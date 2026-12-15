package com.arc_e_tect.book.sedr.familyties.adapters.inbound.web;

import com.arc_e_tect.book.sedr.familyties.application.common.BusinessException;
import com.arc_e_tect.book.sedr.familyties.application.common.ConflictException;
import com.arc_e_tect.book.sedr.familyties.application.common.NotFoundException;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-layer test of the microservice's error handling: every error is answered
 * as RFC 9457 problem details ({@code application/problem+json}).
 */
@DisplayName("RestExceptionHandler")
class RestExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new FailingController())
                .setControllerAdvice(new RestExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("NotFoundException → 404 problem details")
    void notFound_is404Problem() throws Exception {
        expectProblem(mockMvc.perform(get("/fail/not-found")), 404, "Not Found", "/fail/not-found")
                .andExpect(jsonPath("$.detail").value("No person with last name Ghost"));
    }

    @Test
    @DisplayName("ConflictException → 409 problem details")
    void conflict_is409Problem() throws Exception {
        expectProblem(mockMvc.perform(get("/fail/conflict")), 409, "Conflict", "/fail/conflict")
                .andExpect(jsonPath("$.detail").value("Person John Smith already exists"));
    }

    @Test
    @DisplayName("BusinessException → 400 problem details")
    void business_is400Problem() throws Exception {
        expectProblem(mockMvc.perform(get("/fail/business")), 400, "Bad Request", "/fail/business")
                .andExpect(jsonPath("$.detail").value("A person cannot be their own parent"));
    }

    @Test
    @DisplayName("an invalid request body → 400 problem details with an error per field, pointing at the field")
    void invalidBody_is400ProblemWithFieldErrors() throws Exception {
        expectProblem(mockMvc.perform(post("/fail/body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"\",\"lastName\":\"" + "a".repeat(101) + "\"}")),
                400, "Bad Request", "/fail/body")
                .andExpect(jsonPath("$.detail").value("Invalid request content."))
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[*].pointer").value(containsInAnyOrder("#/firstName", "#/lastName")))
                .andExpect(jsonPath("$.errors[*].detail").value(containsInAnyOrder(
                        "First name is required", "Last name is at most 100 characters")));
    }

    @Test
    @DisplayName("an unreadable request body → 400 problem details")
    void unreadableBody_is400Problem() throws Exception {
        expectProblem(mockMvc.perform(post("/fail/body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json")),
                400, "Bad Request", "/fail/body");
    }

    @Test
    @DisplayName("an invalid request parameter → 400 problem details with an error per parameter, without a pointer")
    void invalidParameter_is400ProblemWithErrors() throws Exception {
        expectProblem(mockMvc.perform(get("/fail/parameter")), 400, "Bad Request", "/fail/parameter")
                .andExpect(jsonPath("$.detail").value("Invalid request parameters."))
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].detail").value("lastName: contains invalid characters"))
                .andExpect(jsonPath("$.errors[0].pointer").doesNotExist());
    }

    @Test
    @DisplayName("an unexpected exception → 500 problem details without internal details")
    void unexpected_is500ProblemWithoutDetails() throws Exception {
        expectProblem(mockMvc.perform(get("/fail/unexpected")), 500, "Internal Server Error", "/fail/unexpected")
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred"))
                .andExpect(content().string(not(containsString("secret internal detail"))))
                .andExpect(content().string(not(containsString("NullPointerException"))));
    }

    @Test
    @DisplayName("problem details carry no members of the former error format")
    void problem_hasNoFormerMembers() throws Exception {
        mockMvc.perform(get("/fail/not-found"))
                .andExpect(jsonPath("$.message").doesNotExist())
                .andExpect(jsonPath("$.path").doesNotExist())
                .andExpect(jsonPath("$.timestamp").doesNotExist());
    }

    private static ResultActions expectProblem(ResultActions result, int status, String title, String instance)
            throws Exception {
        return result
                .andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").doesNotExist())
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.instance").value(instance));
    }

    record Person(
            @NotBlank(message = "First name is required") String firstName,
            @Size(max = 100, message = "Last name is at most 100 characters") String lastName) {
    }

    record LastName(@Pattern(regexp = "^[a-zA-Z]+$", message = "contains invalid characters") String lastName) {
    }

    @RestController
    static class FailingController {

        private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        @GetMapping("/fail/not-found")
        void notFound() {
            throw new NotFoundException("No person with last name Ghost");
        }

        @GetMapping("/fail/conflict")
        void conflict() {
            throw new ConflictException("Person John Smith already exists");
        }

        @GetMapping("/fail/business")
        void business() {
            throw new BusinessException("A person cannot be their own parent");
        }

        @PostMapping("/fail/body")
        void body(@RequestBody @Valid Person person) {
            // Never reached: the body is invalid or unreadable
        }

        @GetMapping("/fail/parameter")
        void parameter() {
            throw new ConstraintViolationException(validator.validate(new LastName("Smith; DROP TABLE")));
        }

        @GetMapping("/fail/unexpected")
        void unexpected() {
            throw new NullPointerException("secret internal detail");
        }
    }
}
