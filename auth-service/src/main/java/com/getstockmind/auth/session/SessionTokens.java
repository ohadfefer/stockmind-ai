package com.getstockmind.auth.session;

import java.time.Instant;

/**
 * What a login or signup returns.
 *
 * @param accessToken short-lived JWT that proves who the user is
 * @param accessExpiresAt when the JWT expires
 * @param sessionToken long-lived opaque token, exchanged for a new JWT at refresh
 */
public record SessionTokens(String accessToken, Instant accessExpiresAt, String sessionToken) {
}
