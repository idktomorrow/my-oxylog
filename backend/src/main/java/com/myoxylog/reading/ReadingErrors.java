package com.myoxylog.reading;

import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = ReadingController.class)
class ReadingErrors {

    record ErrorResponse(String message) {}

    @ExceptionHandler(InvalidReadingException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse invalid(InvalidReadingException e) {
        return new ErrorResponse(e.getMessage());
    }

    @ExceptionHandler(ReadingNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ErrorResponse notFound(ReadingNotFoundException e) {
        return new ErrorResponse(e.getMessage());
    }

    /** Body is not valid JSON, a number is not a number, or an option is not one of the known values. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse unreadable() {
        return new ErrorResponse("입력한 내용을 다시 확인해 주세요.");
    }
}
