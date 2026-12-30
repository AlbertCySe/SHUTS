package com.highway.tolling.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/** Turns failed form validation into the { success, message } shape the frontend shows. */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> invalidForm(MethodArgumentNotValidException e) {
        return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "message", e.getBindingResult().getAllErrors().get(0).getDefaultMessage()));
    }
}
