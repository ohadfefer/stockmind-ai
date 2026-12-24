import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

/**
 * Prints a new key pair for signing access tokens, ready to paste into the env files:
 * {@code java scripts/GenerateKeys.java}. It needs only the JDK and writes nothing to disk.
 */
void main() throws Exception {
	KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
	generator.initialize(2048);
	KeyPair pair = generator.generateKeyPair();
	RSAPublicKey publicKey = (RSAPublicKey) pair.getPublic();

	String e = base64Url(publicKey.getPublicExponent());
	String n = base64Url(publicKey.getModulus());
	// RFC 7638 thumbprint: exactly these members, in this order, without spaces.
	byte[] thumbprint = MessageDigest.getInstance("SHA-256")
		.digest("{\"e\":\"%s\",\"kty\":\"RSA\",\"n\":\"%s\"}".formatted(e, n).getBytes(StandardCharsets.UTF_8));
	String kid = Base64.getUrlEncoder().withoutPadding().encodeToString(thumbprint);

	IO.println("# auth-service/.env.local (secret)");
	IO.println("AUTH_JWT_PRIVATE_KEY=" + Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()));
	IO.println();
	IO.println("# frontend/.env.local (public)");
	IO.println("AUTH_JWT_PUBLIC_JWKS={\"keys\":[{\"kty\":\"RSA\",\"alg\":\"RS256\",\"use\":\"sig\",\"kid\":\"%s\",\"e\":\"%s\",\"n\":\"%s\"}]}"
		.formatted(kid, e, n));
}

// JWK numbers are unsigned, but BigInteger adds a leading zero byte for the sign.
String base64Url(BigInteger value) {
	byte[] bytes = value.toByteArray();
	int start = (bytes[0] == 0) ? 1 : 0;
	return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOfRange(bytes, start, bytes.length));
}
