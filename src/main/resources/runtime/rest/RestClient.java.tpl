package {{PACKAGE}}.rest;

import org.jspecify.annotations.Nullable;
import lombok.SneakyThrows;

/** Shared REST facade used by generated REST actions. */
public class {{PREFIX}}RestClient {

	private final {{PREFIX}}RestExecutor executor;

	public {{PREFIX}}RestClient({{PREFIX}}RestExecutor executor) {
		this.executor = executor;
	}

	@SneakyThrows
	public <T> @Nullable T execute({{PREFIX}}RestAction<T> action) {
		return executor.execute(action);
	}
}
