package com.getstockmind.auth.web;

/**
 * The browser's IP address, as seen by the Next.js server. It can be trusted because only
 * a caller with the service key gets this far. It is required: without it, all visitors
 * would share one rate limit.
 */
public final class ClientIp {

	public static final String HEADER = "X-Client-IP";

	private ClientIp() {
	}

}
