package com.getstockmind.auth.account;

import java.nio.charset.StandardCharsets;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SignupRequest(
		@NotBlank(message = "Email is required") @Email(message = "Email is not valid") @Size(max = 254,
				message = "Email is too long") String email,
		@NotNull(message = "Password is required") @Size(min = 8, max = 64,
				message = "Password must be 8 to 64 characters") String password) {

	private static final int BCRYPT_MAX_BYTES = 72;

	/** Bcrypt reads 72 bytes, and a character outside ASCII takes two to four of them. */
	@AssertTrue(message = "Password is too long")
	public boolean isPasswordWithinBcryptLimit() {
		return this.password == null || this.password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;
	}

	@Override
	public String toString() {
		return "SignupRequest[***]";
	}

}
