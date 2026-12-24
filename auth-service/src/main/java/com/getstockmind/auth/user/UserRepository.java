package com.getstockmind.auth.user;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository implements UserDetailsService {

	private final JdbcClient jdbc;

	public UserRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public AuthUser loadUserByUsername(String email) {
		return this.jdbc.sql("SELECT id, email, password_hash FROM auth.users WHERE lower(email) = lower(:email)")
			.param("email", email)
			.query(AuthUser.class)
			.optional()
			.orElseThrow(() -> new UsernameNotFoundException("No user with this email"));
	}

	/**
	 * Returns empty if the email is taken. The unique index decides, so two signups at
	 * the same moment can't both succeed.
	 */
	public Optional<AuthUser> insert(String email, String passwordHash) {
		return this.jdbc.sql("""
				INSERT INTO auth.users (email, password_hash)
				VALUES (lower(:email), :passwordHash)
				ON CONFLICT (lower(email)) DO NOTHING
				RETURNING id, email, password_hash
				""")
			.param("email", email)
			.param("passwordHash", passwordHash)
			.query(AuthUser.class)
			.optional();
	}

}
