package {{PACKAGE}}.action.common;

import java.util.List;

import {{PACKAGE}}.common.Exceptions;
import {{PACKAGE}}.common.Exceptions.ApiException;

/**
 * Runtime exceptions used by the Action API layer.
 */
public class ActionExceptions {

	/**
	 * Aggregates multiple Action API exceptions into one failure.
	 */
	public static class MultipleExceptions extends ApiException {
		/**
		 * Creates an aggregate exception from the given failures.
		 */
		@SuppressWarnings("methodref.receiver.bound")
		public MultipleExceptions(List<ApiException> list) {
			super(list.size()+" errors occurred");
			list.forEach(this::addSuppressed);
		}
	}
}
