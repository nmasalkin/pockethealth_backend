package ru.nmasalkin.backenddevelopment.controller;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiErrorHandler {
    @ExceptionHandler({org.springframework.web.bind.MethodArgumentNotValidException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class})
    public ResponseEntity<String> invalidRequest() {
        return ResponseEntity.badRequest().body("Invalid input");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> invalid(IllegalArgumentException error) {
        boolean missing = error.getMessage() != null && error.getMessage().startsWith("Schedule not found");
        return missing ? ResponseEntity.status(404).body("Schedule not found")
                       : ResponseEntity.badRequest().body("Invalid input");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> conflict() {
        return ResponseEntity.status(409).body("Data conflict");
    }
}
