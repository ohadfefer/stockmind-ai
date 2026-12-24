package com.getstockmind.auth.security;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.web.ErrorResponseException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;

class AttemptThrottleTests {

	private static final String IP = "10.0.0.1";

	private final AtomicLong nanos = new AtomicLong();

	private final AttemptThrottle throttle = new AttemptThrottle(this.nanos::get);

	@Test
	void allowsLoginsAgainWhenTheWindowEnds() {
		failLogins("a@example.com", AttemptThrottle.MAX_FAILURES_PER_EMAIL_AND_IP);
		advance(Duration.ofMinutes(5));

		assertThatExceptionOfType(ErrorResponseException.class)
			.isThrownBy(() -> this.throttle.countLogin("A@example.com", IP))
			.satisfies((ex) -> assertThat(ex.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("600"));

		advance(Duration.ofMinutes(10));
		assertThatNoException().isThrownBy(() -> this.throttle.countLogin("a@example.com", IP));
	}

	@Test
	void limitsOneAddressTryingManyEmails() {
		for (int i = 0; i < AttemptThrottle.MAX_FAILURES_PER_IP; i++) {
			failLogins("user" + i + "@example.com", 1);
		}

		assertThatExceptionOfType(ErrorResponseException.class)
			.isThrownBy(() -> this.throttle.countLogin("another@example.com", IP));
	}

	@Test
	void successfulLoginsDoNotCountAsFailures() {
		succeedLogins("demo@example.com", AttemptThrottle.MAX_FAILURES_PER_IP + 1);

		assertThatNoException().isThrownBy(() -> this.throttle.countLogin("demo@example.com", IP));
	}

	@Test
	void limitsSuccessfulLoginsPerAddress() {
		succeedLogins("demo@example.com", AttemptThrottle.MAX_LOGINS_PER_IP);

		assertThatExceptionOfType(ErrorResponseException.class)
			.isThrownBy(() -> this.throttle.countLogin("demo@example.com", IP));
		assertThatNoException().isThrownBy(() -> this.throttle.countLogin("demo@example.com", "10.0.0.2"));
	}

	@Test
	void ownLoginDoesNotResetTheAddress() {
		for (int i = 0; i < AttemptThrottle.MAX_FAILURES_PER_IP - 1; i++) {
			failLogins("user" + i + "@example.com", 1);
		}
		this.throttle.countLogin("attacker@example.com", IP);
		this.throttle.loginSucceeded("attacker@example.com", IP);
		failLogins("victim@example.com", 1);

		assertThatExceptionOfType(ErrorResponseException.class)
			.isThrownBy(() -> this.throttle.countLogin("victim@example.com", IP));
	}

	@Test
	void refusedAttemptsDoNotCountAgainstTheAddress() {
		failLogins("a@example.com", AttemptThrottle.MAX_FAILURES_PER_EMAIL_AND_IP);
		for (int i = 0; i < AttemptThrottle.MAX_LOGINS_PER_IP; i++) {
			assertThatExceptionOfType(ErrorResponseException.class)
				.isThrownBy(() -> this.throttle.countLogin("a@example.com", IP));
		}

		assertThatNoException().isThrownBy(() -> this.throttle.countLogin("b@example.com", IP));
	}

	@Test
	void limitsSignupsPerAddress() {
		for (int i = 0; i < AttemptThrottle.MAX_SIGNUPS_PER_IP; i++) {
			this.throttle.countSignup(IP);
		}

		assertThatExceptionOfType(ErrorResponseException.class).isThrownBy(() -> this.throttle.countSignup(IP));
		assertThatNoException().isThrownBy(() -> this.throttle.countSignup("10.0.0.2"));
	}

	private void succeedLogins(String email, int times) {
		for (int i = 0; i < times; i++) {
			this.throttle.countLogin(email, IP);
			this.throttle.loginSucceeded(email, IP);
		}
	}

	private void failLogins(String email, int times) {
		for (int i = 0; i < times; i++) {
			this.throttle.countLogin(email, IP);
		}
	}

	private void advance(Duration duration) {
		this.nanos.addAndGet(duration.toNanos());
	}

}
