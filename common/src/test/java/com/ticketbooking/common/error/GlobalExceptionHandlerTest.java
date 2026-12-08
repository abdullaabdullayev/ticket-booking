package com.ticketbooking.common.error;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    enum TestError implements ErrorCode {
        SEAT_ALREADY_HELD;

        @Override public String code() { return name(); }
        @Override public HttpStatus status() { return HttpStatus.CONFLICT; }
        @Override public String title() { return "Seat is not available"; }
    }

    record HoldRequest(@NotBlank String eventId) {}

    @RestController
    static class TestController {
        @GetMapping("/business")
        void business() {
            throw new BusinessException(TestError.SEAT_ALREADY_HELD, "Seat A-12 is already held",
                    Map.of("unavailableSeats", List.of("A-12")));
        }

        @GetMapping("/optimistic")
        void optimistic() {
            throw new OptimisticLockingFailureException("Row was updated by another transaction (version 7)");
        }

        @GetMapping("/pessimistic")
        void pessimistic() {
            throw new PessimisticLockingFailureException("could not obtain lock on row in relation event_seat");
        }

        @GetMapping("/boom")
        void boom() {
            throw new IllegalStateException("secret database password in message");
        }

        @PostMapping("/holds")
        void hold(@Valid @RequestBody HoldRequest request) {
        }

        @GetMapping("/search")
        void search(@RequestParam String city) {
        }
    }

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void businessExceptionBecomesProblemDetailWithCodeAndDetails() throws Exception {
        mvc.perform(get("/business"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("SEAT_ALREADY_HELD"))
                .andExpect(jsonPath("$.title").value("Seat is not available"))
                .andExpect(jsonPath("$.detail").value("Seat A-12 is already held"))
                .andExpect(jsonPath("$.type").value("urn:ticket-booking:error:seat-already-held"))
                .andExpect(jsonPath("$.unavailableSeats[0]").value("A-12"));
    }

    @Test
    void lostOptimisticLockIsConflictNotServerError() throws Exception {
        mvc.perform(get("/optimistic"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"))
                .andExpect(content().string(not(containsString("version 7"))));
    }

    @Test
    void pessimisticLockTimeoutIsConflict() throws Exception {
        mvc.perform(get("/pessimistic"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"))
                .andExpect(content().string(not(containsString("event_seat"))));
    }

    @Test
    void validationErrorsListInvalidFields() throws Exception {
        mvc.perform(post("/holds").contentType(MediaType.APPLICATION_JSON).content("{\"eventId\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("eventId"));
    }

    @Test
    void malformedBodyIsBadRequest() throws Exception {
        mvc.perform(post("/holds").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void missingRequestParameterIsClientErrorNotServerError() throws Exception {
        mvc.perform(get("/search"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void wrongHttpMethodKeepsItsStatus() throws Exception {
        mvc.perform(post("/search"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void unexpectedErrorDoesNotLeakInternalMessage() throws Exception {
        mvc.perform(get("/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("secret"))));
    }
}
