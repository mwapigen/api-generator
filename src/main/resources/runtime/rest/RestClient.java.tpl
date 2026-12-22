package {{PACKAGE}}.rest;

import org.jspecify.annotations.Nullable;
import lombok.SneakyThrows;

/** Shared REST facade used by generated REST actions. */
public class RestClient {

	private final RestExecutor executor;

	/**
	 * Creates a REST client around the given executor.
	 */
	public RestClient(RestExecutor executor) {
		this.executor = executor;
	}

	/**
	 * Executes the given action using this retry policy.
	 */
	@SneakyThrows
	public <T> @Nullable T execute(RestAction<T> action) {
		return executor.execute(action);
	}
}
