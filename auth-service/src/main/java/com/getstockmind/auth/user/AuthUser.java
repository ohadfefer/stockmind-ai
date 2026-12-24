package com.getstockmind.auth.user;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** A row of {@code auth.users}, in the form Spring Security checks passwords against. */
public record AuthUser(UUID id, String email, String passwordHash) implements UserDetails {

	@Override
	public String getUsername() {
		return this.email;
	}

	@Override
	public String getPassword() {
		return this.passwordHash;
	}

	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return List.of();
	}

	@Override
	public String toString() {
		return "AuthUser[id=" + this.id + "]";
	}

}
