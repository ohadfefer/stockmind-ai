package com.getstockmind.auth.session;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

@Component
public class AccessTokenIssuer {

	static final String ISSUER = "https://getstockmind.com";

	/**
	 * Also the longest a stolen or logged-out access token keeps working, since the
	 * frontend verifies it without asking this service.
	 */
	static final Duration LIFETIME = Duration.ofMinutes(15);

	private final JwtEncoder encoder;

	public AccessTokenIssuer(JwtEncoder encoder) {
		this.encoder = encoder;
	}

	public AccessToken issue(UUID userId, String email) {
		// JWT times are whole seconds; round first so accessExpiresAt equals "exp".
		Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
		Instant expiresAt = now.plus(LIFETIME);
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(ISSUER)
			.subject(userId.toString())
			.claim("email", email)
			.issuedAt(now)
			.expiresAt(expiresAt)
			.build();
		JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
		String token = this.encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
		return new AccessToken(token, expiresAt);
	}

}
