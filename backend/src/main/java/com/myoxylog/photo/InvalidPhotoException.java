package com.myoxylog.photo;

/** An upload the app cannot use as a photo. The message is shown to the user. */
class InvalidPhotoException extends RuntimeException {
    InvalidPhotoException(String message) {
        super(message);
    }
}
