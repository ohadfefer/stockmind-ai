package com.getstockmind.auth.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The {@code auth.*} settings. They are validated at startup, so a missing or weak
 * secret stops the deploy instead of failing on the first login.
 *
 * @param serviceKey shared secret the Next.js server sends with every request
 */
@Validated
@ConfigurationProperties("auth")
public record AuthProperties(@NotBlank @Size(min = 32) String serviceKey) {
}
