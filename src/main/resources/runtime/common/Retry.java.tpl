package {{PACKAGE}}.common;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.experimental.StandardException;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class {{PREFIX}}Retry {

	public static <T> T times(Callable<T> function, int n, int delaySeconds, Consumer<RetryContext> onFailure) {
		int run = 0;
		RetryException exception = null;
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

	@StandardException
	public static class RetryException extends RuntimeException {}

	@Data
	@AllArgsConstructor
	public static class RetryContext {
		private boolean doWait;
		private Exception exception;
		private boolean retry;
	}
}
