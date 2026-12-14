package {{PACKAGE}}.common;

import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;

import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base class for API models that keeps every JSON field the typed class does
 * not declare. MediaWiki has no machine-readable result schema, so this is
 * the forward-compatibility escape hatch: unknown data survives a round trip
 * ({@link JsonAnyGetter}) and can be read either as a {@link JsonNode}
 * ({@link #get(String)}), as a typed value ({@link #get(String, TypeReference)})
 * or as a typed view of the whole object ({@link #view(Class)}).
 */
@EqualsAndHashCode
@ToString
public abstract class {{PREFIX}}AnyJson {

	private static final ObjectMapper JSON = JsonMapper.builder().build();

	private final Map<String, JsonNode> jsonFields = new LinkedHashMap<>();

	@JsonAnySetter
	void setJsonField(String key, @Nullable JsonNode value) {
		if(value == null)
			jsonFields.remove(key);
		else
			jsonFields.put(key, value);
	}

	@JsonAnyGetter
	public Map<String, JsonNode> getJsonFields() {
		return jsonFields;
	}

	/** the raw value of a field not modeled by the typed class, or null */
	public @Nullable JsonNode get(String key) {
		return jsonFields.get(key);
	}

	/** an unmodeled field converted to {@code type}, or null */
	public <T> @Nullable T get(String key, TypeReference<T> type) {
		var node = jsonFields.get(key);
		return node == null ? null : JSON.convertValue(node, type);
	}

	/**
	 * Converts this object (including its unmodeled fields) into a typed view.
	 * Useful for response data that is only needed in one place and does not
	 * warrant a permanent response class.
	 */
	public <T> T view(Class<T> type) {
		return JSON.convertValue(this, type);
	}
}
