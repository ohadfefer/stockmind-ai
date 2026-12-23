package com.getstockmind.auth.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

class AuthPropertiesTests {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
		.withUserConfiguration(Config.class);

	@ParameterizedTest
	@ValueSource(strings = { "", "too-short" })
	void refusesToStartWithoutAStrongServiceKey(String key) {
		this.runner.withPropertyValues("auth.service-key=" + key)
			.run((context) -> assertThat(context).hasFailed());
	}

	@Test
	void startsWithAStrongServiceKey() {
		this.runner.withPropertyValues("auth.service-key=0123456789abcdef0123456789abcdef")
			.run((context) -> assertThat(context).hasNotFailed());
	}

	@EnableConfigurationProperties(AuthProperties.class)
	static class Config {
	}

}
