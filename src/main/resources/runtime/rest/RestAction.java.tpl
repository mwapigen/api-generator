package {{PACKAGE}}.rest;

import java.util.EnumSet;

import org.apache.hc.core5.http.Method;

import {{PACKAGE}}.{{PREFIX}}Site;
import org.jspecify.annotations.Nullable;

/**
 * A generated typed REST operation. Implementations provide the request
 * metadata and decode the response into a generated model.
 */
public interface {{PREFIX}}RestAction<T> {

	String operation();

	Method method();

	/** module base path (relative to /rest.php) or an absolute server URL */
	String base();

	String pathTemplate();

	EnumSet<{{PREFIX}}Site> supportedSites();

	void configure({{PREFIX}}RestRequestContext ctx);

	@Nullable T decode({{PREFIX}}RestResponseContext response);
}
