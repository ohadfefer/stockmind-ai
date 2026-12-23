package com.getstockmind.auth.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "auth.service-key=" + ServiceKeyTests.KEY)
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ServiceKeyTests {

	static final String KEY = "test-service-key-0123456789abcdef";

	@Autowired
	private MockMvc mvc;

	@Test
	void healthIsPublic() throws Exception {
		this.mvc.perform(get("/actuator/health"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("UP"));
	}

	@Test
	void requestWithoutKeyIsRejected() throws Exception {
		this.mvc.perform(get("/v1/anything"))
			.andExpect(status().isForbidden())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("invalid_service_key"))
			.andExpect(jsonPath("$.type").value("https://getstockmind.com/problems/invalid_service_key"));
	}

	@Test
	void requestWithWrongKeyIsRejected() throws Exception {
		this.mvc.perform(get("/v1/anything").header(ServiceKeyFilter.HEADER, KEY + "x"))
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
	void requestWithKeyReachesTheApplication() throws Exception {
		this.mvc.perform(get("/v1/anything").header(ServiceKeyFilter.HEADER, KEY)).andExpect(status().isNotFound());
	}

	@Test
	void otherActuatorEndpointsAreNotExposed() throws Exception {
		this.mvc.perform(get("/actuator/env").header(ServiceKeyFilter.HEADER, KEY)).andExpect(status().isNotFound());
	}

}
