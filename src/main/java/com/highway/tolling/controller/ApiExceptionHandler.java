package com.highway.tolling.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/** Turns problems that any endpoint can have into the { success, message } shape the frontend shows. */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> invalidForm(MethodArgumentNotValidException e) {
        return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "message", e.getBindingResult().getAllErrors().get(0).getDefaultMessage()));
    }

    /** The checks before saving passed, but another request was faster, for example with the same vehicle number. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> conflict(DataIntegrityViolationException e) {
        logger.warn("Refused by the database: {}", e.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "success", false,
                "message", "Something else was saved at the same moment. Check the list and try again."));
    }
}
