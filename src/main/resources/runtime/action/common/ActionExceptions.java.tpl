package {{PACKAGE}}.action.common;

import java.util.List;

import {{PACKAGE}}.common.{{PREFIX}}Exceptions;
import {{PACKAGE}}.common.{{PREFIX}}Exceptions.{{PREFIX}}ApiException;

public class {{PREFIX}}ActionExceptions {

	public static class {{PREFIX}}MultipleExceptions extends {{PREFIX}}ApiException {
		@SuppressWarnings("methodref.receiver.bound")
		public {{PREFIX}}MultipleExceptions(List<{{PREFIX}}ApiException> list) {
			super(list.size()+" errors occurred");
			list.forEach(this::addSuppressed);
		}
	}
}
