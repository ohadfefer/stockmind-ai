package com.getstockmind.auth.session;

import java.time.Instant;

/** A signed JWT that the frontend verifies on its own, without calling this service. */
public record AccessToken(String accessToken, Instant accessExpiresAt) {
}
