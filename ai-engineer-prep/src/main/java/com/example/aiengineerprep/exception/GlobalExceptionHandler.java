package com.example.aiengineerprep.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;

@RestControllerAdvice
class GlobalExceptionHandler {

    @ExceptionHandler(ResourceAccessException.class)
    ProblemDetail handleModelUnavailable(ResourceAccessException ex) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                "The AI service is temporarily unavailable. Please try again later.");
    }
}
