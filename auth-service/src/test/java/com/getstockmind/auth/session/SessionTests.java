package com.getstockmind.auth.session;

import java.time.Duration;
import java.time.Instant;

import com.getstockmind.auth.IntegrationTest;
import com.nimbusds.jose.jwk.RSAKey;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SessionTests extends IntegrationTest {

	@Autowired
	private RSAKey signingKey;

	@Test
	void accessTokenCarriesTheUser() throws Exception {
		String email = newEmail();
		signUp(email, PASSWORD);
		ResultActions login = logIn(email, PASSWORD).andExpect(status().isCreated());

		Jwt jwt = NimbusJwtDecoder.withPublicKey(this.signingKey.toRSAPublicKey())
			.build()
			.decode(read(login, "$.accessToken"));
		assertThat(jwt.getSubject()).isEqualTo(userId(email));
		assertThat(jwt.getClaimAsString("email")).isEqualTo(email);
		assertThat(jwt.getClaimAsString("iss")).isEqualTo("https://getstockmind.com");
		assertThat(jwt.getHeaders()).containsEntry("alg", "RS256").containsEntry("kid", this.signingKey.getKeyID());
		assertThat(jwt.getExpiresAt()).isEqualTo(Instant.parse(read(login, "$.accessExpiresAt")))
			.isCloseTo(Instant.now().plus(Duration.ofMinutes(15)), within(Duration.ofSeconds(10)));
	}

	@Test
	void loginIgnoresEmailCase() throws Exception {
		String email = newEmail();
		signUp(email, PASSWORD);

		logIn(email.toUpperCase(), PASSWORD).andExpect(status().isCreated());
	}

	@Test
	void unknownEmailAndWrongPasswordLookTheSame() throws Exception {
		String email = newEmail();
		signUp(email, PASSWORD);

		String wrongPassword = logIn(email, "wrong password").andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("invalid_credentials"))
			.andReturn()
			.getResponse()
			.getContentAsString();
		String unknownEmail = logIn(newEmail(), PASSWORD).andExpect(status().isUnauthorized())
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertThat(unknownEmail).isEqualTo(wrongPassword);
	}

	@Test
	void refusesAnEmailPostgresCannotStore() throws Exception {
		logIn("a\\u0000@example.com", PASSWORD).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Email is not valid."));
	}

	@Test
	void refreshExtendsTheSessionAndKeepsItsToken() throws Exception {
		String email = newEmail();
		String token = read(signUp(email, PASSWORD), "$.sessionToken");
		update(email, "expires_at = NOW() + INTERVAL '1 hour'");

		refresh(token).andExpect(status().isOk())
			.andExpect(jsonPath("$.accessToken").isNotEmpty())
			.andExpect(jsonPath("$.sessionToken").doesNotExist());
		refresh(token).andExpect(status().isOk());

		assertThat(timeLeft(email)).isCloseTo(Duration.ofDays(7), Duration.ofMinutes(1));
	}

	@Test
	void refreshNeverExtendsPastThirtyDays() throws Exception {
		String email = newEmail();
		String token = read(signUp(email, PASSWORD), "$.sessionToken");
		update(email, "created_at = NOW() - INTERVAL '29 days'");

		refresh(token).andExpect(status().isOk());

		assertThat(timeLeft(email)).isCloseTo(Duration.ofDays(1), Duration.ofMinutes(1));
	}

	@Test
	void expiredSessionCannotBeRefreshed() throws Exception {
		String email = newEmail();
		String token = read(signUp(email, PASSWORD), "$.sessionToken");
		update(email, "expires_at = NOW()");

		refresh(token).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("unauthenticated"));
	}

	@Test
	void loginClearsExpiredSessions() throws Exception {
		String email = newEmail();
		signUp(email, PASSWORD);
		update(email, "expires_at = NOW()");

		logIn(email, PASSWORD).andExpect(status().isCreated());

		assertThat(this.jdbc.sql("SELECT COUNT(*) FROM auth.sessions WHERE user_id = ?::uuid")
			.param(userId(email))
			.query(Integer.class)
			.single()).isEqualTo(1);
	}

	@Test
	void logoutEndsOnlyThisSession() throws Exception {
		String email = newEmail();
		String first = read(signUp(email, PASSWORD), "$.sessionToken");
		String second = read(logIn(email, PASSWORD), "$.sessionToken");

		logOut(first).andExpect(status().isNoContent());
		logOut(first).andExpect(status().isNoContent());

		refresh(first).andExpect(status().isUnauthorized());
		refresh(second).andExpect(status().isOk());
	}

	@Test
	void refreshWithoutATokenIsUnauthenticated() throws Exception {
		this.mvc.perform(post("/v1/sessions/refresh").header("X-Service-Key", SERVICE_KEY))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("unauthenticated"));
	}

	@Test
	void tooManyFailuresSlowDownOneAddressWithoutLockingTheAccount() throws Exception {
		String email = newEmail();
		String attacker = newIp();
		signUp(email, PASSWORD);
		for (int i = 0; i < 10; i++) {
			logIn(email, "wrong password", attacker).andExpect(status().isUnauthorized());
		}

		logIn(email, PASSWORD, attacker).andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("too_many_attempts"))
			.andExpect(header().exists("Retry-After"));
		logIn(email, PASSWORD).andExpect(status().isCreated());
	}

	private String userId(String email) {
		return this.jdbc.sql("SELECT id::text FROM auth.users WHERE email = ?")
			.param(email)
			.query(String.class)
			.single();
	}

	private void update(String email, String assignment) {
		this.jdbc.sql("UPDATE auth.sessions SET " + assignment + " WHERE user_id = ?::uuid")
			.param(userId(email))
			.update();
	}

	private Duration timeLeft(String email) {
		return Duration.ofSeconds(this.jdbc
			.sql("SELECT EXTRACT(EPOCH FROM expires_at - NOW())::bigint FROM auth.sessions WHERE user_id = ?::uuid")
			.param(userId(email))
			.query(Long.class)
			.single());
	}

}
