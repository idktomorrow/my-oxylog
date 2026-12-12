package com.myoxylog.reading;

/** A reading the app will not save because a value cannot be right. The message is shown to the user. */
class InvalidReadingException extends RuntimeException {
    InvalidReadingException(String message) {
        super(message);
    }
}
