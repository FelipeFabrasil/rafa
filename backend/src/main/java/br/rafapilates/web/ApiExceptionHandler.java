package br.rafapilates.web;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler(ApiException.class)
  public ResponseEntity<Map<String, String>> handle(ApiException error) {
    return ResponseEntity.status(error.getStatus()).body(Map.of("erro", error.getMessage()));
  }
}
