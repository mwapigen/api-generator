package {{PACKAGE}}.rest;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/** Mutable request-building context populated by generated REST actions. */
public final class {{PREFIX}}RestRequestContext {

	public record FileParam(String name, byte[] data, String filename) {}

	public record FormField(String name, String value) {}

	private String path;
	private final Map<String, List<String>> query = new LinkedHashMap<>();
	private final Map<String, String> headers = new LinkedHashMap<>();
	private final List<FormField> formFields = new ArrayList<>();
	private final List<FileParam> files = new ArrayList<>();
	private boolean multipart;
	private @Nullable Object jsonBody;

	public {{PREFIX}}RestRequestContext(String pathTemplate) {
		this.path = pathTemplate;
	}

	public void path(String name, @Nullable Object value) {
		if(value == null)
			throw new IllegalArgumentException("Missing required path parameter " + name);
		path = path.replace("{" + name + "}", {{PREFIX}}RestUri.encodeSegment(String.valueOf(value)));
	}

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

	public void header(String name, @Nullable Object value) {
		if(value != null)
			headers.put(name, String.valueOf(value));
	}

	public void jsonBody(Object body) {
		this.jsonBody = body;
	}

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

	public void file(String name, byte @Nullable [] data, String filename) {
		if(data != null)
			files.add(new FileParam(name, data, filename));
	}

	public void multipart() {
		this.multipart = true;
	}

	public String path() {
		return path;
	}

	public Map<String, List<String>> query() {
		return query;
	}

	public Map<String, String> headers() {
		return headers;
	}

	public List<FormField> formFields() {
		return formFields;
	}

	public List<FileParam> files() {
		return files;
	}

	public boolean isMultipart() {
		return multipart;
	}

	public @Nullable Object jsonBody() {
		return jsonBody;
	}
}
