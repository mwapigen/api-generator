package {{PACKAGE}}.rest;

import java.util.EnumSet;

import org.apache.hc.core5.http.Method;

import {{PACKAGE}}.Site;
import org.jspecify.annotations.Nullable;

/**
 * A generated typed REST operation. Implementations provide the request
 * metadata and decode the response into a generated model.
 */
public interface RestAction<T> {

	/**
	 * Returns the operation id from the OpenAPI specification.
	 *
	 * @return the operation id
	 */
	String operation();

	/**
	 * Returns the HTTP method used by this operation.
	 *
	 * @return the HTTP method
	 */
	Method method();

	/** module base path (relative to /rest.php) or an absolute server URL */
	String base();

	/**
	 * Returns the URL path template for this operation.
	 *
	 * @return the path template
	 */
	String pathTemplate();

	/**
	 * Returns the sites on which this operation is supported.
	 *
	 * @return the supported sites
	 */
	EnumSet<Site> supportedSites();

	/**
	 * Populates the request context with this operation's parameters and body.
	 *
	 * @param ctx the mutable request context
	 */
	void configure(RestRequestContext ctx);

	/**
	 * Decodes a successful HTTP response into the operation's result type.
	 *
	 * @param response the captured response
	 * @return the decoded result, or {@code null} when the response is empty
	 */
	@Nullable T decode(RestResponseContext response);
}
