package {{PACKAGE}}.common;

import java.io.IOException;
import java.util.List;

import {{PACKAGE}}.responses.{{PREFIX}}WrappedResponse.{{PREFIX}}ApiError;
import {{PACKAGE}}.responses.{{PREFIX}}IResponse;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.StandardException;

public class {{PREFIX}}Exceptions {

	@Getter
	@RequiredArgsConstructor
	public static class {{PREFIX}}ValidationException extends {{PREFIX}}ApiRuntimeException {
		private final {{PREFIX}}IResponse<?> failed;

		public {{PREFIX}}ValidationException(String message, {{PREFIX}}IResponse<?> failed) {
			super("Failed validation: "+message+" on:\n"+failed);
			this.failed = failed;
		}
	}

	@Getter
	@StandardException
	public static class {{PREFIX}}ApiException extends IOException {
		private {{PREFIX}}ApiError apiError;
	}

	@Getter
	@StandardException
	public static class {{PREFIX}}MissingPageException extends {{PREFIX}}ApiException {
	}

	public static class {{PREFIX}}MultipleExceptions extends {{PREFIX}}ApiException {
		public {{PREFIX}}MultipleExceptions(List<{{PREFIX}}ApiException> list) {
			super(list.size()+" errors occurred");
			list.forEach(this::addSuppressed);
		}
	}

	@StandardException
	public static class {{PREFIX}}ApiRuntimeException extends RuntimeException {}

	public static {{PREFIX}}ApiException from({{PREFIX}}ApiError error) {
		{{PREFIX}}ApiException e = switch(error.getCode()) {
			case "missingtitle" -> new {{PREFIX}}MissingPageException(error.getText());
			default -> new {{PREFIX}}ApiException(error.getCode()+": "+error.getText());
		};
		e.apiError = error;
		return e;
	}

}
