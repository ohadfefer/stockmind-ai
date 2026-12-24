package com.getstockmind.auth;

import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;

import com.getstockmind.auth.security.ServiceKeyFilter;
import com.getstockmind.auth.web.ClientIp;
import com.jayway.jsonpath.JsonPath;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Runs the whole service against a real Postgres built from the project's own migration
 * files. It connects as {@code auth_service}, so a missing grant fails here and not in
 * production.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTest {

	protected static final String SERVICE_KEY = "test-service-key-0123456789abcdef";

	protected static final String PASSWORD = "correct horse battery";

	private static final String DB_PASSWORD = "test";

	private static final AtomicInteger counter = new AtomicInteger();

	// Shared by all test classes and removed by Testcontainers when the JVM exits.
	private static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine")
		.withCopyFileToContainer(MountableFile.forHostPath("../migrations/001_create_users.sql"),
				"/docker-entrypoint-initdb.d/001.sql")
		.withCopyFileToContainer(MountableFile.forHostPath("../migrations/029_create_auth_schema.sql"),
				"/docker-entrypoint-initdb.d/029.sql")
		.withCopyToContainer(Transferable.of("ALTER ROLE auth_service PASSWORD '" + DB_PASSWORD + "';"),
				"/docker-entrypoint-initdb.d/030.sql");

	static {
		postgres.start();
	}

	@Autowired
	protected MockMvc mvc;

	@Autowired
	protected JdbcClient jdbc;

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", postgres::getJdbcUrl);
		registry.add("spring.datasource.username", () -> "auth_service");
		registry.add("spring.datasource.password", () -> DB_PASSWORD);
		registry.add("auth.service-key", () -> SERVICE_KEY);
		registry.add("auth.jwt-private-key", IntegrationTest::newPrivateKey);
	}

	private static String newPrivateKey() {
		try {
			KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
			generator.initialize(2048);
			return Base64.getEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	/** The database is shared, so each test uses its own user and address. */
	protected static String newEmail() {
		return "user" + counter.incrementAndGet() + "@example.com";
	}

	protected static String newIp() {
		int n = counter.incrementAndGet();
		return "10.0." + (n / 256) + "." + (n % 256);
	}

	protected ResultActions signUp(String email, String password) throws Exception {
		return this.mvc.perform(json(post("/v1/users"), email, password, newIp()));
	}

	protected ResultActions logIn(String email, String password) throws Exception {
		return logIn(email, password, newIp());
	}

	protected ResultActions logIn(String email, String password, String ip) throws Exception {
		return this.mvc.perform(json(post("/v1/sessions"), email, password, ip));
	}

	protected ResultActions refresh(String sessionToken) throws Exception {
		return this.mvc.perform(post("/v1/sessions/refresh").header(ServiceKeyFilter.HEADER, SERVICE_KEY)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + sessionToken));
	}

	protected ResultActions logOut(String sessionToken) throws Exception {
		return this.mvc.perform(delete("/v1/sessions/current").header(ServiceKeyFilter.HEADER, SERVICE_KEY)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + sessionToken));
	}

	protected static String read(ResultActions result, String path) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
	}

	private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String email,
			String password, String ip) {
		return request.header(ServiceKeyFilter.HEADER, SERVICE_KEY)
			.header(ClientIp.HEADER, ip)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password));
	}

}
