package com.getstockmind.auth.config;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration
public class JwtConfig {

	/**
	 * The key's ID is its thumbprint, the same one {@code scripts/GenerateKeys.java}
	 * writes into the public key set. That lets the frontend hold the old and the new
	 * public key while a key is being replaced.
	 */
	@Bean
	RSAKey signingKey(AuthProperties properties) {
		try {
			KeyFactory rsa = KeyFactory.getInstance("RSA");
			byte[] encoded = Base64.getDecoder().decode(properties.jwtPrivateKey().strip());
			RSAPrivateCrtKey privateKey = (RSAPrivateCrtKey) rsa.generatePrivate(new PKCS8EncodedKeySpec(encoded));
			RSAPublicKey publicKey = (RSAPublicKey) rsa
				.generatePublic(new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
			return new RSAKey.Builder(publicKey).privateKey(privateKey).keyIDFromThumbprint().build();
		}
		catch (IllegalArgumentException | GeneralSecurityException | JOSEException ex) {
			throw new IllegalStateException("AUTH_JWT_PRIVATE_KEY is not a base64 PKCS#8 RSA key", ex);
		}
	}

	@Bean
	JwtEncoder jwtEncoder(RSAKey signingKey) {
		return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(signingKey)));
	}

}
