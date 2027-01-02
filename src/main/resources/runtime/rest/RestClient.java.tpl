package {{PACKAGE}}.rest;

import java.io.IOException;

import org.jspecify.annotations.Nullable;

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
	public <T> @Nullable T execute(RestAction<T> action) throws IOException {
		return executor.execute(action);
	}
}
