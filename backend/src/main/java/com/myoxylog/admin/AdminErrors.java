package com.myoxylog.admin;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = AdminErrors.class)
class AdminErrors {

    record ErrorResponse(String message) {}

    /** A request the admin can fix; carries the HTTP status and a plain-Korean message. */
    static class AdminRequestException extends RuntimeException {
        final HttpStatus status;

        AdminRequestException(HttpStatus status, String message) {
            super(message);
            this.status = status;
        }
    }

    @ExceptionHandler(AdminRequestException.class)
    ResponseEntity<ErrorResponse> refused(AdminRequestException e) {
        return ResponseEntity.status(e.status).body(new ErrorResponse(e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorResponse> unreadable() {
        return ResponseEntity.badRequest().body(new ErrorResponse("입력한 내용을 다시 확인해 주세요."));
    }
}
