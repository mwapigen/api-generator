package {{PACKAGE}}.action.common;

import java.util.function.BinaryOperator;
import java.util.function.Consumer;
import java.util.function.Function;

import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.support.ClassicRequestBuilder;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.action.ActionExecutor;
import {{PACKAGE}}.action.parameters.QueryTokensType;
import {{PACKAGE}}.common.ApiResponse;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * A generated Action API module that can build a request and describe its supported sites.
 */
public interface Module<RESPONSE extends ApiResponse> {

	/**
	 * Adds this module and its submodules to the supplied request context.
	 */
	public void buildRequest(RequestContext ctx);

	/**
	 * Returns the traversal builder for this module.
	 */
	public Builder builder();

	/**
	 * Returns the sites on which this module is supported.
	 */
	public java.util.EnumSet<{{PACKAGE}}.Site> supportedSites();

	/**
	 * Returns the typed response class for this action, or {@code null} when
	 * no response class is registered.
	 */
	public default @Nullable Class<RESPONSE> responseType() {
		return null;
	}

	/**
	 * Returns the top-level JSON field holding this action's result, or
	 * {@code null} to use the action name. Actions such as {@code smwbrowse}
	 * return their result under {@code query} instead of their action name.
	 */
	public default @Nullable String responseKey() {
		return null;
	}

	/** the continuation key this module emits (e.g. {@code accontinue}), or null */
	public default @Nullable String continuationKey() {
		return null;
	}

	/** the user-requested total result count, or null when the user wants all */
	public default @Nullable Long requestedLimit() {
		return null;
	}

	/** overrides the per-request limit while following continuations */
	public default void applyLimitOverride(@Nullable Integer limit) {}

	/** number of results of this module in one response batch */
	public default long countResults(@Nullable JsonNode response) {
		return 0L;
	}

	/**
	 * Mutable request-building context passed to generated modules.
	 */
	public static record RequestContext(ActionExecutor api, ClassicRequestBuilder req, String paramPrefix, boolean forceNewToken) {

		/**
		 * Adds a non-null parameter to the request.
		 */
		public void addParameter(String key, @Nullable Object val) {
			if(val != null)
				req.addParameter(paramPrefix+key, val.toString());
		}

		/** adds a binary parameter as multipart/form-data */
		public void addFileParameter(String key, byte[] data, String filename) {
			var entity = MultipartEntityBuilder.create()
				.addBinaryBody(paramPrefix+key, data, ContentType.APPLICATION_OCTET_STREAM, filename)
				.build();
			req.setEntity(entity);
		}

		/** rejects a parameter or value that is not available on the target site */
		public void checkSupported(String name, java.util.Collection<{{PACKAGE}}.Site> supported) {
			if(supported.containsAll({{PACKAGE}}.Site.SET_ALL))
				return;
			if(!supported.contains(api.getSite()))
				throw new {{PACKAGE}}.action.ActionExecutor.UnsupportedParameterException(name, api.getSite());
		}

		/**
		 * Rejects a parameter or value that is not available on the target site.
		 */
		public void checkSupported(String name, {{PACKAGE}}.Site... supported) {
			var set = java.util.EnumSet.noneOf({{PACKAGE}}.Site.class);
			java.util.Collections.addAll(set, supported);
			checkSupported(name, set);
		}

		/**
		 * Returns a CSRF token for the given token type, requesting one when needed.
		 */
		public String requestToken(QueryTokensType type) {
			return api.requestToken(type, forceNewToken);
		}

		/**
		 * Returns a child context with an extended parameter prefix.
		 */
		public RequestContext appendParamPrefix(String app) {
			return new RequestContext(api, req, paramPrefix+app, forceNewToken);
		}
	}

	/**
	 * Traverses a module and its submodules.
	 */
	public abstract class Builder {

		/**
		 * Visits this module and all nested submodules.
		 */
		public abstract void forEachModule(Consumer<Module<?>> c);

		/**
		 * Returns this module and all nested submodules.
		 */
		public java.util.List<Module<?>> listModules() {
			var list = new java.util.ArrayList<Module<?>>();
			forEachModule(list::add);
			return list;
		}

		/**
		 * Maps and reduces this module and all nested submodules.
		 */
		public abstract <T> T mapReduce(Function<Module<?>, T> map, BinaryOperator<T> reduce);

		/**
		 * Returns true when the request must use POST.
		 */
		public boolean requiresPost() {
			return mapReduce(m->m.builder().internalRequiresPost(), (a,b)->a||b);
		}

		protected abstract boolean internalRequiresPost();
	}
}
