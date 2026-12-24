package com.getstockmind.auth.config;

import com.getstockmind.auth.security.ServiceKeyEntryPoint;
import com.getstockmind.auth.security.ServiceKeyFilter;
import jakarta.servlet.DispatcherType;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * The only client is the Next.js server, never a browser. Every request is therefore
 * authenticated by the service key alone: no cookies, no HTTP session, and so nothing
 * for CSRF protection to protect.
 */
@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, AuthProperties properties,
			ServiceKeyEntryPoint entryPoint) throws Exception {
		return http
			.csrf(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable)
			.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			// Built here rather than as a bean: Spring Boot would also register a Filter
			// bean with the servlet container and run it outside this chain.
			.addFilterBefore(new ServiceKeyFilter(properties.serviceKey()),
					UsernamePasswordAuthenticationFilter.class)
			.authorizeHttpRequests((requests) -> requests
				// The internal forward to /error, after the original request was already
				// handled. Without this, those errors would all come back as a 403.
				.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
				.requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
				.anyRequest().hasRole(ServiceKeyFilter.ROLE))
			.exceptionHandling((exceptions) -> exceptions.authenticationEntryPoint(entryPoint))
			.build();
	}

	/**
	 * Checks a user's email and password. For an unknown email the provider still hashes
	 * the password, so the response time doesn't reveal which emails have an account.
	 */
	@Bean
	AuthenticationManager authenticationManager(UserDetailsService users, PasswordEncoder passwordEncoder) {
		DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
		provider.setPasswordEncoder(passwordEncoder);
		return new ProviderManager(provider);
	}

	/** Bcrypt today. Each hash names its algorithm, so a later change keeps old passwords working. */
	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

}
