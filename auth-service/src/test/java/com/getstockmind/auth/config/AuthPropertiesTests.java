package com.getstockmind.auth.config;

import org.junit.jupiter.api.Test;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** Loads the real application.yml, without a developer's own .env.local. */
class AuthPropertiesTests {

	private static final String STRONG_KEY = "0123456789abcdef0123456789abcdef";

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withPropertyValues("spring.profiles.active=test")
		.withInitializer(new ConfigDataApplicationContextInitializer())
		.withUserConfiguration(Config.class);

	@Test
	void refusesToStartWithoutSecrets() {
		this.runner.run((context) -> assertThat(context.getStartupFailure())
			.hasStackTraceContaining("AUTH_SERVICE_KEY must be set"));
	}

	@Test
	void refusesAShortServiceKeyWithoutPrintingIt() {
		this.runner.withPropertyValues("AUTH_SERVICE_KEY=too-short", "AUTH_JWT_PRIVATE_KEY=x")
			.run((context) -> assertThat(context.getStartupFailure())
				.hasStackTraceContaining("AUTH_SERVICE_KEY must be set")
				.satisfies((ex) -> assertThat(ex).hasRootCauseMessage(
						"AUTH_SERVICE_KEY must be set to at least 32 characters")));
	}

	@Test
	void refusesToStartWithoutASigningKey() {
		this.runner.withPropertyValues("AUTH_SERVICE_KEY=" + STRONG_KEY)
			.run((context) -> assertThat(context.getStartupFailure())
				.hasStackTraceContaining("AUTH_JWT_PRIVATE_KEY must be set"));
	}

	@Test
	void neverPrintsSecrets() {
		assertThat(new AuthProperties(STRONG_KEY, "private")).asString()
			.doesNotContain(STRONG_KEY)
			.doesNotContain("private");
	}

	@EnableConfigurationProperties(AuthProperties.class)
	static class Config {
	}

}
