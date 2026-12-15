package {{PACKAGE}}.rest;

import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.Nullable;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Captures the response of a REST call for typed decoding by generated actions. */
public record {{PREFIX}}RestResponseContext(int status, @Nullable String contentType,
		byte[] body, ObjectMapper json) {

	public String text() {
		return new String(body, StandardCharsets.UTF_8);
	}

	public @Nullable JsonNode jsonNode() {
		if(body.length == 0)
			return null;
		return json.readTree(body);
	}

	public <T> @Nullable T readJson(Class<T> type) {
		if(body.length == 0)
			return null;
		return json.readValue(body, type);
	}

	public <T> @Nullable T readJson(TypeReference<T> type) {
		if(body.length == 0)
			return null;
		return json.readValue(body, type);
	}
}
