package com.autoflow.security;

/** Principal placed in the SecurityContext after a valid JWT is presented. */
public record AuthenticatedUser(String id, String email, String name) {}
