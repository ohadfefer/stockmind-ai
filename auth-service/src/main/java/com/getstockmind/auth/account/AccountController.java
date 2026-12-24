package com.getstockmind.auth.account;

import com.getstockmind.auth.session.SessionTokens;
import com.getstockmind.auth.web.ClientIp;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccountController {

	private final AccountService accounts;

	public AccountController(AccountService accounts) {
		this.accounts = accounts;
	}

	@PostMapping("/v1/users")
	@ResponseStatus(HttpStatus.CREATED)
	SessionTokens signUp(@Valid @RequestBody SignupRequest request, @RequestHeader(ClientIp.HEADER) String clientIp) {
		return this.accounts.signUp(request.email(), request.password(), clientIp);
	}

}
