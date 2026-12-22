package {{PACKAGE}}.action.common;

/**
 * A module that accepts a caller-supplied CSRF token.
 */
/**
 * A module that accepts a caller-supplied CSRF token.
 */
public interface TokenModule {

	/**
	 * Sets the CSRF token to send with this request.
	 *
	 * @param token the CSRF token
	 * @return this module for fluent chaining
	 */
	TokenModule token(String token);
}
