package com.workspaceba.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class JiraException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public JiraException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
}
