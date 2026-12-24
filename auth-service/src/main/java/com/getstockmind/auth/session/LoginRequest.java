package com.getstockmind.auth.session;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record LoginRequest(
		@NotBlank(message = "Email is required") @Email(message = "Email is not valid") @Size(max = 254,
				message = "Email is too long") String email,
		@NotEmpty(message = "Password is required") @Size(max = 64, message = "Password is too long") String password) {

	@Override
	public String toString() {
		return "LoginRequest[***]";
	}

}
