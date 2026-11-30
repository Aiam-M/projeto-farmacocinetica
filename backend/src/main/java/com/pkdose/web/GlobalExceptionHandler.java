package com.pkdose.web;

import com.pkdose.pk.PkServiceException;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private ResponseEntity<Map<String, Object>> body(HttpStatus st, String msg, List<String> det, Object extra) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("timestamp", OffsetDateTime.now().toString());
        m.put("status", st.value());
        m.put("erro", st.getReasonPhrase());
        m.put("mensagem", msg);
        m.put("detalhes", det == null ? List.of() : det);
        if (extra != null) m.put("extra", extra);
        return ResponseEntity.status(st).body(m);
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Map<String, Object>> api(ApiException e) {
        log.warn("erro de negócio status={} msg={} detalhes={}", e.getStatus().value(), e.getMessage(), e.getDetalhes());
        return body(e.getStatus(), e.getMessage(), e.getDetalhes(), e.getExtra());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> invalid(MethodArgumentNotValidException e) {
        List<String> det = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField().replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase() + ": " + f.getDefaultMessage()).toList();
        log.warn("validação 422: {}", det);
        return body(HttpStatus.UNPROCESSABLE_ENTITY, "Dados de entrada inválidos", det, null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, Object>> unreadable(HttpMessageNotReadableException e) {
        log.warn("corpo ilegível: {}", e.getMostSpecificCause().getMessage());
        return body(HttpStatus.BAD_REQUEST, "Corpo da requisição ilegível ou com tipo incorreto",
                List.of(String.valueOf(e.getMostSpecificCause().getMessage())), null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<Map<String, Object>> mismatch(MethodArgumentTypeMismatchException e) {
        return body(HttpStatus.BAD_REQUEST, "Parâmetro '" + e.getName() + "' com valor inválido", null, null);
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    ResponseEntity<Map<String, Object>> semRota(org.springframework.web.servlet.resource.NoResourceFoundException e) {
        return body(HttpStatus.NOT_FOUND, "Rota inexistente: " + e.getResourcePath(), null, null);
    }

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    ResponseEntity<Map<String, Object>> metodo(org.springframework.web.HttpRequestMethodNotSupportedException e) {
        return body(HttpStatus.METHOD_NOT_ALLOWED, "Método " + e.getMethod() + " não suportado nesta rota", null, null);
    }

    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    ResponseEntity<Map<String, Object>> tipo(org.springframework.web.HttpMediaTypeNotSupportedException e) {
        return body(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Content-Type não suportado", null, null);
    }

    @ExceptionHandler(PkServiceException.class)
    ResponseEntity<Map<String, Object>> pk(PkServiceException e) {
        log.error("falha no pk-service: {}", e.getMessage());
        return body(e.getStatus(), e.getMessage(), null, null);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String, Object>> other(Exception e) {
        log.error("erro inesperado", e);
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno", null, null);
    }
}
