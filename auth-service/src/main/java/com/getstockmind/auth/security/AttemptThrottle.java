package com.getstockmind.auth.security;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import com.getstockmind.auth.web.Problems;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponseException;

/**
 * Limits password guessing, mass signups and floods of logins.
 * <p>
 * Every limit includes the client's IP, and none is per account alone. The demo account's
 * password is public, so an account-wide lock would let anyone lock the demo for everyone.
 * <p>
 * The counters live in memory, which works because the service runs as one instance.
 */
@Component
public class AttemptThrottle {

	static final Duration WINDOW = Duration.ofMinutes(15);

	/**
	 * Includes successful logins. The demo password is public, and each login costs a slow
	 * password check and a session row. High enough for an office behind one address.
	 */
	static final int MAX_LOGINS_PER_IP = 100;

	static final int MAX_FAILURES_PER_EMAIL_AND_IP = 10;

	static final int MAX_FAILURES_PER_IP = 50;

	static final int MAX_SIGNUPS_PER_IP = 10;

	// Bounds the memory a flood of different addresses could take.
	private static final int MAX_TRACKED = 50_000;

	private static final Logger logger = LoggerFactory.getLogger(AttemptThrottle.class);

	private final Cache<Key, AtomicInteger> attempts;

	@Autowired
	public AttemptThrottle() {
		this(Ticker.systemTicker());
	}

	AttemptThrottle(Ticker ticker) {
		// The window runs from a key's first attempt: counting up changes the value in
		// place, which Caffeine doesn't see as a write.
		this.attempts = Caffeine.newBuilder()
			.expireAfterWrite(WINDOW)
			.maximumSize(MAX_TRACKED)
			.ticker(ticker)
			.build();
	}

	/**
	 * Counts a login before the password is checked, so many parallel guesses can't all
	 * slip in before the first one fails. It counts as a failure until proven otherwise.
	 */
	public void countLogin(String email, String clientIp) {
		count(new Limit(Key.login(clientIp), MAX_LOGINS_PER_IP),
				new Limit(Key.failedLogin(clientIp), MAX_FAILURES_PER_IP),
				new Limit(Key.failedLogin(clientIp, email), MAX_FAILURES_PER_EMAIL_AND_IP));
	}

	/** The login still counts toward {@link #MAX_LOGINS_PER_IP}, only not as a failure. */
	public void loginSucceeded(String email, String clientIp) {
		this.attempts.invalidate(Key.failedLogin(clientIp, email));
		// Only this attempt. Clearing the IP's count would let an attacker reset it by
		// logging in to an account of their own.
		uncount(Key.failedLogin(clientIp));
	}

	/** Takes back the failure of a login that ended before its password was checked. */
	public void cancelLogin(String email, String clientIp) {
		uncount(Key.failedLogin(clientIp, email));
		uncount(Key.failedLogin(clientIp));
	}

	public void countSignup(String clientIp) {
		count(new Limit(Key.signup(clientIp), MAX_SIGNUPS_PER_IP));
	}

	/**
	 * Counts one attempt toward every limit, or toward none if one of them is reached. A
	 * refused attempt never got to the password check, and counting it would let a short
	 * burst use up the whole address's limit.
	 */
	private void count(Limit... limits) {
		for (int i = 0; i < limits.length; i++) {
			Limit limit = limits[i];
			if (this.attempts.get(limit.key(), (key) -> new AtomicInteger()).incrementAndGet() > limit.max()) {
				for (int counted = 0; counted <= i; counted++) {
					uncount(limits[counted].key());
				}
				// Which limit was hit, but not who: no email or address in the logs.
				logger.warn("Too many {} attempts, limit {}", limit.key().action(), limit.max());
				throw tooManyAttempts(limit.key());
			}
		}
	}

	private void uncount(Key key) {
		AtomicInteger count = this.attempts.getIfPresent(key);
		if (count != null) {
			count.decrementAndGet();
		}
	}

	private ErrorResponseException tooManyAttempts(Key key) {
		Duration age = this.attempts.policy()
			.expireAfterWrite()
			.flatMap((policy) -> policy.ageOf(key))
			.orElse(Duration.ZERO);
		ErrorResponseException exception = Problems.exception(HttpStatus.TOO_MANY_REQUESTS, "too_many_attempts",
				"Too many attempts");
		exception.getHeaders()
			.set(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, WINDOW.minus(age).toSeconds())));
		return exception;
	}

	private record Limit(Key key, int max) {
	}

	private record Key(String action, String clientIp, String email) {

		static Key login(String clientIp) {
			return new Key("login", clientIp, null);
		}

		static Key failedLogin(String clientIp) {
			return new Key("failed login", clientIp, null);
		}

		static Key failedLogin(String clientIp, String email) {
			return new Key("failed login", clientIp, email.toLowerCase(Locale.ROOT));
		}

		static Key signup(String clientIp) {
			return new Key("signup", clientIp, null);
		}

	}

}
