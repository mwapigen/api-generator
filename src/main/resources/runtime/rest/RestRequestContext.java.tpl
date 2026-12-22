package {{PACKAGE}}.rest;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/** Mutable request-building context populated by generated REST actions. */
public final class RestRequestContext {

	/**
	 * One multipart file parameter.
	 */
	public record FileParam(String name, byte[] data, String filename) {}

	/**
	 * One form-encoded field.
	 */
	public record FormField(String name, String value) {}

	private String path;
	private final Map<String, List<String>> query = new LinkedHashMap<>();
	private final Map<String, String> headers = new LinkedHashMap<>();
	private final List<FormField> formFields = new ArrayList<>();
	private final List<FileParam> files = new ArrayList<>();
	private boolean multipart;
	private @Nullable Object jsonBody;

	/**
	 * Creates a request context for the given path template.
	 */
	public RestRequestContext(String pathTemplate) {
		this.path = pathTemplate;
	}

	/**
	 * Replaces a path template parameter with the encoded value.
	 */
	public void path(String name, @Nullable Object value) {
		if(value == null)
			throw new IllegalArgumentException("Missing required path parameter " + name);
		path = path.replace("{" + name + "}", RestUri.encodeSegment(String.valueOf(value)));
	}

	/**
	 * Adds a query parameter value; collections and arrays add multiple values.
	 */
	public void query(String name, @Nullable Object value) {
		addQueryValues(name, value);
	}

	private void addQueryValues(String name, @Nullable Object value) {
		if(value == null)
			return;
		if(value instanceof Collection<?> values) {
			for(var v : values)
				addQueryValues(name, v);
			return;
		}
		if(value.getClass().isArray()) {
			int length = Array.getLength(value);
			for(int i = 0; i < length; i++)
				addQueryValues(name, Array.get(value, i));
			return;
		}
		query.computeIfAbsent(name, k -> new ArrayList<>()).add(String.valueOf(value));
	}

	/**
	 * Sets a request header.
	 */
	public void header(String name, @Nullable Object value) {
		if(value != null)
			headers.put(name, String.valueOf(value));
	}

	/**
	 * Sets the JSON request body.
	 */
	public void jsonBody(Object body) {
		this.jsonBody = body;
	}

	/**
	 * Adds a form-encoded field value; collections and arrays add multiple values.
	 */
	public void form(String name, @Nullable Object value) {
		if(value == null)
			return;
		if(value instanceof Collection<?> values) {
			for(var v : values)
				form(name, v);
			return;
		}
		if(value.getClass().isArray()) {
			int length = Array.getLength(value);
			for(int i = 0; i < length; i++)
				form(name, Array.get(value, i));
			return;
		}
		formFields.add(new FormField(name, String.valueOf(value)));
	}

	/**
	 * Adds a multipart file parameter.
	 */
	public void file(String name, byte @Nullable [] data, String filename) {
		if(data != null)
			files.add(new FileParam(name, data, filename));
	}

	/**
	 * Marks the request as multipart form data.
	 */
	public void multipart() {
		this.multipart = true;
	}

	/**
	 * Returns the current request path.
	 */
	public String path() {
		return path;
	}

	/**
	 * Returns the query parameters.
	 */
	public Map<String, List<String>> query() {
		return query;
	}

	/**
	 * Returns the request headers.
	 */
	public Map<String, String> headers() {
		return headers;
	}

	/**
	 * Returns the form-encoded fields.
	 */
	public List<FormField> formFields() {
		return formFields;
	}

	/**
	 * Returns the multipart file parameters.
	 */
	public List<FileParam> files() {
		return files;
	}

	/**
	 * Returns whether this request uses multipart form data.
	 */
	public boolean isMultipart() {
		return multipart;
	}

	/**
	 * Returns the JSON request body.
	 */
	public @Nullable Object jsonBody() {
		return jsonBody;
	}
}
