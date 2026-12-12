package com.myoxylog.reading;

/**
 * The reading does not exist or is not the user's own. Both look the same to the caller, so
 * nobody can learn whether someone else's reading exists.
 */
class ReadingNotFoundException extends RuntimeException {
    ReadingNotFoundException() {
        super("이 기록을 찾을 수 없어요. 이미 지웠을 수 있어요.");
    }
}
