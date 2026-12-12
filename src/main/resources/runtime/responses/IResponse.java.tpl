package {{PACKAGE}}.responses;

public interface {{PREFIX}}IResponse<T extends {{PREFIX}}IResponse<T>> {

	public default void validate() {}

	public default void addContinuedResults(T more) {
		throw new UnsupportedOperationException();
	}
}
