package {{PACKAGE}}.responses;

/**
 * Marker interface for typed API responses. Responses may validate themselves
 * after deserialization; the executor calls {@link #validate()} exactly once,
 * after continuation batches have been merged.
 */
public interface {{PREFIX}}ApiResponse {

	public default void validate() {}
}
