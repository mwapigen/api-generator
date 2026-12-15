package {{PACKAGE}}.rest;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** URL encoding helpers for REST path segments and query values. */
public final class {{PREFIX}}RestUri {
	private {{PREFIX}}RestUri() {}

	public static String encodeSegment(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
	}

	public static String encodeQuery(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
	}
}
