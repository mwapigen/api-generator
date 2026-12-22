package {{PACKAGE}}.rest;

import {{PACKAGE}}.common.Exceptions.ApiException;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/** Error returned by a MediaWiki REST API request. */
@Getter
public class RestException extends ApiException {

	private final int status;
	private final @Nullable String errorKey;
	private final @Nullable String responseBody;

	/**
	 * Creates a REST exception for the given status and payload.
	 */
	public RestException(int status, @Nullable String errorKey, String message,
			@Nullable String responseBody) {
		super(message);
		this.status = status;
		this.errorKey = errorKey;
		this.responseBody = responseBody;
	}
}
