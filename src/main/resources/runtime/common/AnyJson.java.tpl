package {{PACKAGE}}.common;

import java.util.Collections;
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
 * ({@link #get(String)}), as a typed value
 * ({@link #get(String, TypeReference)}) or as a typed view of the whole object
 * ({@link #view(Class)}).
 *
 * <p>The backing map is allocated lazily the first time an unknown field is
 * encountered; models without unknown fields do not pay for an empty map.
 */
@EqualsAndHashCode
@ToString
public abstract class AnyJson {

	private static final ObjectMapper JSON = JsonMapper.builder().build();

	private @Nullable Map<String, JsonNode> jsonFields;

	@JsonAnySetter
	void setJsonField(String key, @Nullable JsonNode value) {
		if(value == null) {
			if(jsonFields != null) {
				jsonFields.remove(key);
				if(jsonFields.isEmpty())
					jsonFields = null;
			}
			return;
		}
		if(jsonFields == null)
			jsonFields = new LinkedHashMap<>();
		jsonFields.put(key, value);
	}

	/**
	 * Returns the retained unknown JSON fields keyed by raw name. The returned
	 * map is empty when no unknown fields were present and is never modifiable.
	 */
	@JsonAnyGetter
	public Map<String, JsonNode> getJsonFields() {
		return jsonFields == null
			? Collections.emptyMap()
			: Collections.unmodifiableMap(jsonFields);
	}

	/**
	 * Returns the raw value of a field not modeled by the typed class, or null.
	 */
	public @Nullable JsonNode get(String key) {
		return jsonFields == null ? null : jsonFields.get(key);
	}

	/**
	 * Returns an unmodeled field converted to {@code type}, or null.
	 */
	public <T> @Nullable T get(String key, TypeReference<T> type) {
		var node = jsonFields == null ? null : jsonFields.get(key);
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
