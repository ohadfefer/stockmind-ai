package com.getstockmind.auth.security;

import com.getstockmind.auth.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(OutputCaptureExtension.class)
class ServiceKeyTests extends IntegrationTest {

	@Test
	void healthIsPublic() throws Exception {
		this.mvc.perform(get("/actuator/health"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("UP"));
	}

	@Test
	void requestWithoutKeyIsRejected() throws Exception {
		this.mvc.perform(post("/v1/sessions"))
			.andExpect(status().isForbidden())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("invalid_service_key"))
			.andExpect(jsonPath("$.type").value("https://getstockmind.com/problems/invalid_service_key"));
	}

	@Test
	void requestWithWrongKeyIsRejected() throws Exception {
		this.mvc.perform(post("/v1/sessions").header(ServiceKeyFilter.HEADER, SERVICE_KEY + "x"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("invalid_service_key"));
	}

	@Test
	void rejectionIsLoggedWithoutTheKey(CapturedOutput output) throws Exception {
		this.mvc.perform(get("/v1/anything"));
		this.mvc.perform(get("/v1/anything").header(ServiceKeyFilter.HEADER, "some-wrong-key"));

		assertThat(output).contains("Rejected GET request: missing service key")
			.contains("Rejected GET request: wrong service key")
			.doesNotContain("some-wrong-key");
	}

	@Test
	void otherActuatorEndpointsAreNotExposed() throws Exception {
		this.mvc.perform(get("/actuator/env").header(ServiceKeyFilter.HEADER, SERVICE_KEY))
			.andExpect(status().isNotFound());
	}

}
