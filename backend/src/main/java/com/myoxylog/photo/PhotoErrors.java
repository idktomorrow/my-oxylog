package com.myoxylog.photo;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@RestControllerAdvice(assignableTypes = PhotoController.class)
class PhotoErrors {

    record ErrorResponse(String message) {}

    @ExceptionHandler(InvalidPhotoException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse invalid(InvalidPhotoException e) {
        return new ErrorResponse(e.getMessage());
    }

    @ExceptionHandler(UploadRefusedException.class)
    @ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
    ErrorResponse refused(UploadRefusedException e) {
        return new ErrorResponse(e.getMessage());
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse missing() {
        return new ErrorResponse("사진을 골라 주세요.");
    }

    /** Thrown while reading the request, before a controller is chosen; see {@link UploadTooLargeErrors}. */
    static final String TOO_LARGE = "사진이 너무 커요. 다른 사진으로 해 주세요.";

    @RestControllerAdvice
    static class UploadTooLargeErrors {
        @ExceptionHandler(MaxUploadSizeExceededException.class)
        @ResponseStatus(HttpStatus.CONTENT_TOO_LARGE)
        ErrorResponse tooLarge() {
            return new ErrorResponse(TOO_LARGE);
        }
    }
}
