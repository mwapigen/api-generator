package {{PACKAGE}}.common;

import java.util.List;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.StandardException;
import org.jspecify.annotations.Nullable;

public class {{PREFIX}}Exceptions {

	@Getter
	@RequiredArgsConstructor
	public static class {{PREFIX}}ValidationException extends {{PREFIX}}ApiRuntimeException {
		private final {{PREFIX}}ApiResponse failed;

		public {{PREFIX}}ValidationException(String message, {{PREFIX}}ApiResponse failed) {
			super("Failed validation: "+message+" on:\n"+failed);
			this.failed = failed;
		}
	}

	@Getter
	@StandardException
	public static class {{PREFIX}}ApiException extends java.io.IOException {
		private @Nullable {{PREFIX}}ApiMessage apiError;
	}

	@Getter
	@StandardException
	public static class {{PREFIX}}MissingPageException extends {{PREFIX}}ApiException {
	}


	@StandardException
	public static class {{PREFIX}}ApiRuntimeException extends RuntimeException {}

	public static {{PREFIX}}ApiException from({{PREFIX}}ApiMessage error) {
		var rawCode = error.getCode();
		var rawText = error.getText();
		var code = rawCode == null ? "" : rawCode;
		var text = rawText == null ? "" : rawText;
		{{PREFIX}}ApiException e = switch(code) {
			case "missingtitle" -> new {{PREFIX}}MissingPageException(text);
			default -> new {{PREFIX}}ApiException(code+": "+text);
		};
		e.apiError = error;
		return e;
	}

}
