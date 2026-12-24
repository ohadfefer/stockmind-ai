package com.getstockmind.auth.account;

import com.getstockmind.auth.security.AttemptThrottle;
import com.getstockmind.auth.session.SessionService;
import com.getstockmind.auth.session.SessionTokens;
import com.getstockmind.auth.user.AuthUser;
import com.getstockmind.auth.user.UserRepository;
import com.getstockmind.auth.web.Problems;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AccountService {

	private final UserRepository users;

	private final SessionService sessions;

	private final PasswordEncoder passwordEncoder;

	private final AttemptThrottle throttle;

	private final TransactionTemplate transaction;

	public AccountService(UserRepository users, SessionService sessions, PasswordEncoder passwordEncoder,
			AttemptThrottle throttle, TransactionTemplate transaction) {
		this.users = users;
		this.sessions = sessions;
		this.passwordEncoder = passwordEncoder;
		this.throttle = throttle;
		this.transaction = transaction;
	}

	/** Creates the account and logs it in. */
	public SessionTokens signUp(String email, String password, String clientIp) {
		this.throttle.countSignup(clientIp);
		// Hashing is slow on purpose, so do it before a database connection is held.
		String passwordHash = this.passwordEncoder.encode(password);
		return this.transaction.execute((status) -> {
			AuthUser user = this.users.insert(email, passwordHash)
				.orElseThrow(() -> Problems.exception(HttpStatus.CONFLICT, "email_taken",
						"An account with this email already exists"));
			return this.sessions.open(user);
		});
	}

}
