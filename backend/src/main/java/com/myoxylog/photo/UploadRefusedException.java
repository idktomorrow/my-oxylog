package com.myoxylog.photo;

/** The user may not upload another photo right now; the message says why, in plain Korean. */
class UploadRefusedException extends RuntimeException {

    UploadRefusedException(String message) {
        super(message);
    }
}
