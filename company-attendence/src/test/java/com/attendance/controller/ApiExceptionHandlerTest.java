package com.attendance.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void shouldReturnOriginalStatusAndReadableReason() {
        ResponseStatusException exception = new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "GPS location is required outside the approved office network.");

        ResponseEntity<Map<String, Object>> response =
                handler.handleResponseStatusException(exception);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(400, response.getBody().get("status"));
        assertEquals(
                "GPS location is required outside the approved office network.",
                response.getBody().get("message"));
    }

    @Test
    void shouldUseSafeMessageWhenReasonIsMissing() {
        ResponseStatusException exception =
                new ResponseStatusException(HttpStatus.BAD_REQUEST);

        ResponseEntity<Map<String, Object>> response =
                handler.handleResponseStatusException(exception);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(
                "Request could not be completed.",
                response.getBody().get("message"));
    }
}
