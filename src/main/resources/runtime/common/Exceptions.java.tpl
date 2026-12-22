package {{PACKAGE}}.common;

import java.util.List;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.StandardException;
import org.jspecify.annotations.Nullable;

/**
 * Exception types shared by the generated API clients.
 */
public class Exceptions {

	/**
	 * Thrown when a response fails model validation.
	 */
	@Getter
	@RequiredArgsConstructor
	public static class ValidationException extends ApiRuntimeException {
		private final ApiResponse failed;

		/**
		 * Creates a validation exception for the failed response.
		 */
		public ValidationException(String message, ApiResponse failed) {
			super("Failed validation: "+message+" on:\n"+failed);
			this.failed = failed;
		}
	}

	/**
	 * Checked API failure caused by an error response or parsing problem.
	 */
	@Getter
	@StandardException
	public static class ApiException extends java.io.IOException {
		private @Nullable ApiMessage apiError;
	}

	/**
	 * Thrown when a requested page does not exist.
	 */
	@Getter
	@StandardException
	public static class MissingPageException extends ApiException {
	}


	/**
	 * Unchecked wrapper for API/client runtime failures.
	 */
	@StandardException
	public static class ApiRuntimeException extends RuntimeException {}

	/**
	 * Creates a checked API exception from an API error message.
	 */
	public static ApiException from(ApiMessage error) {
		var rawCode = error.getCode();
		var rawText = error.getText();
		var code = rawCode == null ? "" : rawCode;
		var text = rawText == null ? "" : rawText;
		ApiException e = switch(code) {
			case "missingtitle" -> new MissingPageException(text);
			default -> new ApiException(code+": "+text);
		};
		e.apiError = error;
		return e;
	}

}
