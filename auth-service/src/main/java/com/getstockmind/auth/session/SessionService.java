package com.getstockmind.auth.session;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

import com.getstockmind.auth.security.AttemptThrottle;
import com.getstockmind.auth.user.AuthUser;
import com.getstockmind.auth.web.Problems;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

@Service
public class SessionService {

	private static final int TOKEN_BYTES = 32;

	private final SecureRandom random = new SecureRandom();

	private final AuthenticationManager authenticationManager;

	private final AttemptThrottle throttle;

	private final SessionRepository sessions;

	private final AccessTokenIssuer accessTokens;

	public SessionService(AuthenticationManager authenticationManager, AttemptThrottle throttle,
			SessionRepository sessions, AccessTokenIssuer accessTokens) {
		this.authenticationManager = authenticationManager;
		this.throttle = throttle;
		this.sessions = sessions;
		this.accessTokens = accessTokens;
	}

	public SessionTokens logIn(String email, String password, String clientIp) {
		this.throttle.countLogin(email, clientIp);
		AuthUser user = authenticate(email, password, clientIp);
		this.throttle.loginSucceeded(email, clientIp);
		// There is no cleanup job, so each login clears that user's old sessions.
		this.sessions.deleteExpired(user.id());
		return open(user);
	}

	/** Starts a session for a user whose identity is already established. */
	public SessionTokens open(AuthUser user) {
		byte[] bytes = new byte[TOKEN_BYTES];
		this.random.nextBytes(bytes);
		String sessionToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		this.sessions.insert(user.id(), hash(sessionToken));
		AccessToken access = this.accessTokens.issue(user.id(), user.email());
		return new SessionTokens(access.accessToken(), access.accessExpiresAt(), sessionToken);
	}

	/**
	 * Issues a new access token. The session token stays the same: replacing it on each
	 * refresh would make parallel requests from one browser log each other out.
	 */
	public AccessToken refresh(String sessionToken) {
		return this.sessions.extend(hash(sessionToken))
			.map((user) -> this.accessTokens.issue(user.id(), user.email()))
			.orElseThrow(() -> Problems.exception(HttpStatus.UNAUTHORIZED, "unauthenticated",
					"Authentication required"));
	}

	public void logOut(String sessionToken) {
		this.sessions.delete(hash(sessionToken));
	}

	private AuthUser authenticate(String email, String password, String clientIp) {
		try {
			return (AuthUser) this.authenticationManager
				.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(email, password))
				.getPrincipal();
		}
		catch (BadCredentialsException ex) {
			// The same answer for an unknown email and a wrong password.
			throw Problems.exception(HttpStatus.UNAUTHORIZED, "invalid_credentials", "Wrong email or password");
		}
		catch (AuthenticationException ex) {
			// The database failed, so the password was never checked. An outage must not use
			// up the user's attempts.
			this.throttle.cancelLogin(email, clientIp);
			throw ex;
		}
	}

	// A fast hash is enough here, unlike for passwords: the token is 256 random bits, so
	// there is nothing to guess.
	private static byte[] hash(String token) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("Every JVM has SHA-256", ex);
		}
	}

}
