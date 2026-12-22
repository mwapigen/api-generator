package {{PACKAGE}}.rest;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** URL encoding helpers for REST path segments and query values. */
public final class RestUri {
	private RestUri() {}

	/**
	 * Encodes a value for use as a URL path segment.
	 */
	public static String encodeSegment(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
	}

	/**
	 * Encodes a value for use in a URL query string.
	 */
	public static String encodeQuery(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
	}
}
