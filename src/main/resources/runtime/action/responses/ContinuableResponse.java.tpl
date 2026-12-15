package {{PACKAGE}}.action.responses;

import {{PACKAGE}}.common.{{PREFIX}}ApiResponse;
/**
 * Optional interface for response types that merge their own continuation
 * batches. The built-in executor merges raw JSON before binding, so this is
 * only needed by custom response classes that want to control the merge.
 */
public interface {{PREFIX}}ContinuableResponse<T extends {{PREFIX}}ApiResponse> extends {{PREFIX}}ApiResponse {

	public void addContinuedResults(T more);
}
