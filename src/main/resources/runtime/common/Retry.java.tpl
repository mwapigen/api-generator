package {{PACKAGE}}.common;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.experimental.StandardException;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

/**
 * Retry strategy configuration and execution helpers.
 */
@Slf4j
public class Retry {

	/**
	 * Default maximum number of attempts.
	 */
	public static final int DEFAULT_MAX_ATTEMPTS = 10;
	/**
	 * Default delay between attempts in seconds.
	 */
	public static final int DEFAULT_DELAY_SECONDS = 30;

	/** the default policy: up to ten attempts with a fixed delay */
	public static final RetryStrategy DEFAULT = new RetryStrategy() {
		/** {@inheritDoc} */
		@Override
		public <T> @Nullable T execute(Callable<T> action, Consumer<RetryContext> onFailure) {
			return times(action, DEFAULT_MAX_ATTEMPTS, DEFAULT_DELAY_SECONDS, onFailure);
		}
	};

	/** a policy with the given attempt count and fixed delay */
	public static RetryStrategy of(int n, int delaySeconds) {
		return new RetryStrategy() {
			/** {@inheritDoc} */
			@Override
			public <T> @Nullable T execute(Callable<T> action, Consumer<RetryContext> onFailure) {
				return times(action, n, delaySeconds, onFailure);
			}
		};
	}

	/**
	 * Executes an action up to {@code n} times with a fixed delay.
	 */
	public static <T> @Nullable T times(Callable<T> function, int n, int delaySeconds, Consumer<RetryContext> onFailure) {
		int run = 0;
		@Nullable RetryException exception = null;
		while(true) {
			try {
				return function.call();
			} catch(Exception e) {
				run++;
				if(exception == null) {
					exception = new RetryException("Failed after (at most) "+n+" retries", e);
				}
				else {
					exception.addSuppressed(e);
				}

				var ctx = new RetryContext(true, e, true);
				try {
					onFailure.accept(ctx);
				} catch (Exception e1) {
					exception.addSuppressed(e1);
				}
				if(run >= n || !ctx.isRetry()) {
					throw exception;
				}

				log.info("Failed {} times, will retry in {}s", run, delaySeconds, e);
				if(delaySeconds > 0 && ctx.isDoWait()) {
					try {
						Thread.sleep(delaySeconds * 1000L);
					} catch(InterruptedException ie) {
						Thread.currentThread().interrupt();
					}
				}
			}
		}
	}

	/**
	 * Thrown when all retry attempts are exhausted.
	 */
	@StandardException
	public static class RetryException extends RuntimeException {}

	/**
	 * Per-attempt retry context passed to failure callbacks.
	 */
	@Data
	@AllArgsConstructor
	public static class RetryContext {
		private boolean doWait;
		private Exception exception;
		private boolean retry;
	}
}
