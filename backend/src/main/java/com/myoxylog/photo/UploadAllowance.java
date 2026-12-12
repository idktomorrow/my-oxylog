package com.myoxylog.photo;

import java.util.Optional;

import com.myoxylog.auth.CurrentUser;

/**
 * Asked before an upload is even read: may this user store another photo now? The demo account
 * (체험 계정) is limited this way; real accounts always may.
 */
public interface UploadAllowance {

    /** A plain-Korean reason when the upload is refused, empty when it may go ahead. */
    Optional<String> refusal(CurrentUser user);
}
