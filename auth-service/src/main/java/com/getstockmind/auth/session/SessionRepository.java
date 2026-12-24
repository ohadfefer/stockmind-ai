package com.getstockmind.auth.session;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Stores sessions by the hash of their token. All times come from the database clock. */
@Repository
public class SessionRepository {

	/** A session ends after this long without a refresh. */
	static final Duration IDLE_LIFETIME = Duration.ofDays(7);

	/** A session ends this long after login, however active it is. */
	static final Duration MAX_LIFETIME = Duration.ofDays(30);

	private final JdbcClient jdbc;

	public SessionRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public void insert(UUID userId, byte[] tokenHash) {
		this.jdbc.sql("""
				INSERT INTO auth.sessions (user_id, token_hash, expires_at)
				VALUES (:userId, :tokenHash, NOW() + make_interval(secs => :idleSeconds))
				""")
			.param("userId", userId)
			.param("tokenHash", tokenHash)
			.param("idleSeconds", IDLE_LIFETIME.toSeconds())
			.update();
	}

	/** Extends a live session and returns its user, or empty if it expired or was ended. */
	public Optional<SessionUser> extend(byte[] tokenHash) {
		return this.jdbc.sql("""
				UPDATE auth.sessions s
				SET last_used_at = NOW(),
				    expires_at = LEAST(NOW() + make_interval(secs => :idleSeconds),
				                       s.created_at + make_interval(secs => :maxSeconds))
				FROM auth.users u
				WHERE s.token_hash = :tokenHash
				  AND s.expires_at > NOW()
				  AND u.id = s.user_id
				RETURNING u.id, u.email
				""")
			.param("tokenHash", tokenHash)
			.param("idleSeconds", IDLE_LIFETIME.toSeconds())
			.param("maxSeconds", MAX_LIFETIME.toSeconds())
			.query(SessionUser.class)
			.optional();
	}

	public void delete(byte[] tokenHash) {
		this.jdbc.sql("DELETE FROM auth.sessions WHERE token_hash = :tokenHash").param("tokenHash", tokenHash).update();
	}

	public void deleteExpired(UUID userId) {
		this.jdbc.sql("DELETE FROM auth.sessions WHERE user_id = :userId AND expires_at <= NOW()")
			.param("userId", userId)
			.update();
	}

	public record SessionUser(UUID id, String email) {
	}

}
