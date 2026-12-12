package com.myoxylog.auth;

import com.myoxylog.account.Role;

/**
 * The logged-in account. Get it in a controller with {@code @AuthenticationPrincipal CurrentUser user}.
 * {@code demo} is true for the shared 체험 계정 (demo account).
 */
public record CurrentUser(long accountId, String username, Role role, boolean demo) {}
