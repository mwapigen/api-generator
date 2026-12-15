package {{PACKAGE}}.rest;

import {{PACKAGE}}.common.{{PREFIX}}Exceptions.{{PREFIX}}ApiException;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/** Error returned by a MediaWiki REST API request. */
@Getter
public class {{PREFIX}}RestException extends {{PREFIX}}ApiException {

	private final int status;
	private final @Nullable String errorKey;
	private final @Nullable String responseBody;

	public {{PREFIX}}RestException(int status, @Nullable String errorKey, String message,
			@Nullable String responseBody) {
		super(message);
		this.status = status;
		this.errorKey = errorKey;
		this.responseBody = responseBody;
	}
}
