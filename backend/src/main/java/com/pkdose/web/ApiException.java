package com.pkdose.web;

import java.util.List;
import org.springframework.http.HttpStatus;

/** Erro de negócio com status HTTP e lista de detalhes. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final List<String> detalhes;
    private final Object extra;

    public ApiException(HttpStatus status, String message, List<String> detalhes, Object extra) {
        super(message);
        this.status = status;
        this.detalhes = detalhes == null ? List.of() : detalhes;
        this.extra = extra;
    }

    public static ApiException notFound(String msg) {
        return new ApiException(HttpStatus.NOT_FOUND, msg, null, null);
    }

    /** 422: dados de entrada inválidos / fora de faixa. */
    public static ApiException unprocessable(String msg, List<String> detalhes) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, msg, detalhes, null);
    }

    /** 409: conflito (fármaco incompleto, nome duplicado). */
    public static ApiException conflict(String msg, List<String> detalhes, Object extra) {
        return new ApiException(HttpStatus.CONFLICT, msg, detalhes, extra);
    }

    public HttpStatus getStatus() { return status; }
    public List<String> getDetalhes() { return detalhes; }
    public Object getExtra() { return extra; }
}
