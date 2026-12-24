package com.getstockmind.auth.account;

import com.getstockmind.auth.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(OutputCaptureExtension.class)
class SignupTests extends IntegrationTest {

	@Test
	void createsAccountAndLogsIn() throws Exception {
		String email = newEmail();
		String sessionToken = read(signUp(email, PASSWORD).andExpect(status().isCreated())
			.andExpect(jsonPath("$.accessToken").isNotEmpty())
			.andExpect(jsonPath("$.accessExpiresAt").isNotEmpty()), "$.sessionToken");

		refresh(sessionToken).andExpect(status().isOk());
		logIn(email, PASSWORD).andExpect(status().isCreated());
	}

	@Test
	void storesOnlyAPasswordHash() throws Exception {
		String email = newEmail();
		signUp(email, PASSWORD);

		assertThat(this.jdbc.sql("SELECT password_hash FROM auth.users WHERE email = ?")
			.param(email)
			.query(String.class)
			.single()).startsWith("{bcrypt}");
	}

	@Test
	void refusesATakenEmailWhateverItsCase() throws Exception {
		String email = newEmail();
		signUp(email, PASSWORD).andExpect(status().isCreated());

		signUp(email.toUpperCase(), PASSWORD).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("email_taken"));
	}

	@ParameterizedTest
	@CsvSource({ "not-an-email, long-enough, Email is not valid.", "'', long-enough, Email is required.",
			"a@example.com, short, Password must be 8 to 64 characters." })
	void explainsInvalidInput(String email, String password, String detail) throws Exception {
		signUp(email, password).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("invalid_request"))
			.andExpect(jsonPath("$.detail").value(detail));
	}

	@Test
	void acceptsAPasswordOfSpacesAtSignupAndLogin() throws Exception {
		String email = newEmail();
		signUp(email, " ".repeat(8)).andExpect(status().isCreated());

		logIn(email, " ".repeat(8)).andExpect(status().isCreated());
	}

	@Test
	void refusesAPasswordOverBcryptsByteLimit() throws Exception {
		// 40 characters, but 80 bytes.
		signUp(newEmail(), "é".repeat(40)).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Password is too long."));
	}

	@Test
	void neverLogsARejectedPassword(CapturedOutput output) throws Exception {
		signUp(newEmail(), "hunter2").andExpect(status().isBadRequest());

		assertThat(output).doesNotContain("hunter2");
	}

}
