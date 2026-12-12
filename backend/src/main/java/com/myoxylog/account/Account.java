package com.myoxylog.account;

public record Account(long id, String username, String passwordHash, Role role) {}
