package com.getstockmind.auth.web;

import java.io.InputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import com.getstockmind.auth.IntegrationTest;
import com.getstockmind.auth.security.ServiceKeyFilter;
import com.getstockmind.auth.user.UserRepository;
import org.junit.jupiter.api.Test;

import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ErrorResponseTests extends IntegrationTest {

	@MockitoSpyBean
	private UserRepository users;

	@LocalServerPort
	private int port;

	@Test
	void unknownPathHasACode() throws Exception {
		this.mvc.perform(get("/v1/anything").header(ServiceKeyFilter.HEADER, SERVICE_KEY))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("not_found"));
	}

	@Test
	void malformedJsonIsABadRequest() throws Exception {
		this.mvc
			.perform(post("/v1/sessions").header(ServiceKeyFilter.HEADER, SERVICE_KEY)
				.header(ClientIp.HEADER, newIp())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("invalid_request"));
	}

	@Test
	void missingClientIpIsABadRequest() throws Exception {
		this.mvc
			.perform(post("/v1/sessions").header(ServiceKeyFilter.HEADER, SERVICE_KEY)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"a@example.com\",\"password\":\"long-enough\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("invalid_request"));
	}

	@Test
	void databaseFailureDuringLoginIsAServerErrorWithoutDetails() throws Exception {
		doThrow(new DataAccessResourceFailureException("secret-host unreachable")).when(this.users)
			.loadUserByUsername(any());

		String body = logIn(newEmail(), PASSWORD).andExpect(status().isInternalServerError())
			.andExpect(jsonPath("$.code").value("internal_error"))
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertThat(body).doesNotContain("secret-host");
	}

	@Test
	void databaseFailuresDoNotUseUpLoginAttempts() throws Exception {
		String email = newEmail();
		String ip = newIp();
		signUp(email, PASSWORD);
		doThrow(new DataAccessResourceFailureException("down")).when(this.users).loadUserByUsername(any());
		for (int i = 0; i < 11; i++) {
			logIn(email, PASSWORD, ip).andExpect(status().isInternalServerError());
		}

		doCallRealMethod().when(this.users).loadUserByUsername(any());
		logIn(email, PASSWORD, ip).andExpect(status().isCreated());
	}

	/**
	 * Spring Security's firewall refuses "//" before any controller runs, so the answer
	 * comes from the server's own forward to /error. MockMvc doesn't do that forward, and
	 * HTTP clients tidy up the path, hence the plain socket.
	 */
	@Test
	void serverErrorPageKeepsTheOriginalStatus() throws Exception {
		try (Socket socket = new Socket("localhost", this.port)) {
			String request = "GET /v1//x HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n"
					+ ServiceKeyFilter.HEADER + ": " + SERVICE_KEY + "\r\n\r\n";
			socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
			InputStream in = socket.getInputStream();
			assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).startsWith("HTTP/1.1 400");
		}
	}

}
