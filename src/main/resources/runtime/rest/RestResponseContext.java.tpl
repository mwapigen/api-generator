package {{PACKAGE}}.rest;

import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.Nullable;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Captures the response of a REST call for typed decoding by generated actions. */
public record RestResponseContext(int status, @Nullable String contentType,
		byte[] body, ObjectMapper json) {

	/**
	 * Returns the response body as text.
	 */
	public String text() {
		return new String(body, StandardCharsets.UTF_8);
	}

	/**
	 * Returns the parsed JSON response tree.
	 */
	public @Nullable JsonNode jsonNode() {
		if(body.length == 0)
			return null;
		return json.readTree(body);
	}

	/**
	 * Reads the response body as the requested JSON type.
	 */
	public <T> @Nullable T readJson(Class<T> type) {
		if(body.length == 0)
			return null;
		return json.readValue(body, type);
	}

	/**
	 * Reads the response body as the requested JSON type.
	 */
	public <T> @Nullable T readJson(TypeReference<T> type) {
		if(body.length == 0)
			return null;
		return json.readValue(body, type);
	}
}
