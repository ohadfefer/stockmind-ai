package com.getstockmind.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The {@code auth.*} settings. They are checked at startup, so a missing or weak secret
 * stops the deploy instead of failing on the first login.
 * <p>
 * The checks are plain code rather than validation annotations because Spring Boot logs
 * the value an annotation rejects, and these values are secrets.
 *
 * @param serviceKey shared secret the Next.js server sends with every request
 * @param jwtPrivateKey RSA key that signs access tokens, as base64 PKCS#8
 */
@ConfigurationProperties("auth")
public record AuthProperties(String serviceKey, String jwtPrivateKey) {

	private static final int MIN_SERVICE_KEY_LENGTH = 32;

	public AuthProperties {
		if (serviceKey == null || serviceKey.strip().length() < MIN_SERVICE_KEY_LENGTH) {
			throw new IllegalArgumentException(
					"AUTH_SERVICE_KEY must be set to at least " + MIN_SERVICE_KEY_LENGTH + " characters");
		}
		if (jwtPrivateKey == null || jwtPrivateKey.isBlank()) {
			throw new IllegalArgumentException("AUTH_JWT_PRIVATE_KEY must be set");
		}
	}

	@Override
	public String toString() {
		return "AuthProperties[serviceKey=***, jwtPrivateKey=***]";
	}

}
