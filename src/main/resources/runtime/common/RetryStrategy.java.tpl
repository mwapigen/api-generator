package {{PACKAGE}}.common;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

/**
 * Pluggable retry policy used by the executor. The default implementation is
 * {@link {{PREFIX}}Retry#DEFAULT}; pass a custom implementation to an executor
 * or client constructor to change retry/backoff behavior.
 */
public interface {{PREFIX}}RetryStrategy {

	/**
	 * Executes {@code action}, invoking {@code onFailure} after each failed
	 * attempt so the caller can decide whether another attempt is useful.
	 */
	<T> @Nullable T execute(Callable<T> action, Consumer<{{PREFIX}}Retry.RetryContext> onFailure) throws Exception;
}
