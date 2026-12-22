package {{PACKAGE}}.common;

/**
 * Marker interface for typed API responses. Responses may validate themselves
 * after deserialization; the executor calls {@link #validate()} exactly once,
 * after continuation batches have been merged.
 */
public interface ApiResponse {

	/**
	 * Validates this response and throws on invalid data.
	 */
	public default void validate() {}
}
