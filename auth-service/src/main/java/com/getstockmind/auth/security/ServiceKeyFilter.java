package com.getstockmind.auth.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates the calling server by its shared key. It only recognizes the caller;
 * rejecting requests without a valid key is left to the authorization rules, so public
 * endpoints stay public.
 */
public class ServiceKeyFilter extends OncePerRequestFilter {

	public static final String HEADER = "X-Service-Key";

	public static final String ROLE = "SERVICE";

	private final byte[] expectedKey;

	public ServiceKeyFilter(String serviceKey) {
		this.expectedKey = serviceKey.getBytes(StandardCharsets.UTF_8);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String key = request.getHeader(HEADER);
		if (key != null && matches(key)) {
			SecurityContext context = SecurityContextHolder.createEmptyContext();
			context.setAuthentication(new PreAuthenticatedAuthenticationToken("frontend", null,
					AuthorityUtils.createAuthorityList("ROLE_" + ROLE)));
			SecurityContextHolder.setContext(context);
		}
		chain.doFilter(request, response);
	}

	// String.equals stops at the first wrong character, so its timing would leak how much
	// of a guess is right. MessageDigest.isEqual takes the same time either way.
	private boolean matches(String key) {
		return MessageDigest.isEqual(this.expectedKey, key.getBytes(StandardCharsets.UTF_8));
	}

}
