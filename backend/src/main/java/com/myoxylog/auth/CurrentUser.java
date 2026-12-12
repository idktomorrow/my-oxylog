package com.myoxylog.auth;

import com.myoxylog.account.Role;

/** The logged-in account. Get it in a controller with {@code @AuthenticationPrincipal CurrentUser user}. */
public record CurrentUser(long accountId, String username, Role role) {}
