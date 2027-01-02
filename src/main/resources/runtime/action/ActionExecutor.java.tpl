package {{PACKAGE}}.action;

import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.support.ClassicRequestBuilder;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.action.modules.Json;
import {{PACKAGE}}.action.modules.Main;
import {{PACKAGE}}.action.modules.Query;
import {{PACKAGE}}.action.modules.QueryTokens;
import {{PACKAGE}}.action.parameters.JsonFormatversion;
import {{PACKAGE}}.action.parameters.MainAction.MainActionModule;
import {{PACKAGE}}.action.parameters.MainErrorformat;
import {{PACKAGE}}.action.parameters.MainFormat.MainFormatModule;
import {{PACKAGE}}.action.parameters.QueryTokensType;
import {{PACKAGE}}.common.Exceptions;
import {{PACKAGE}}.action.common.ActionExceptions;
import {{PACKAGE}}.common.Exceptions.ApiException;
import {{PACKAGE}}.common.Exceptions.MissingPageException;
import {{PACKAGE}}.common.Exceptions.ApiRuntimeException;
import {{PACKAGE}}.action.common.JsonMerge;
import {{PACKAGE}}.action.common.Module;
import {{PACKAGE}}.common.HttpTransport;
import {{PACKAGE}}.common.pageref.MWTitle;
import {{PACKAGE}}.common.pageref.PageCache;
import {{PACKAGE}}.common.pageref.PageId;
import {{PACKAGE}}.common.pageref.PageIdResolver;
import {{PACKAGE}}.common.pageref.PageRef;
import {{PACKAGE}}.common.pageref.PageRefFull;
import {{PACKAGE}}.common.pageref.PageTitle;
import {{PACKAGE}}.common.Retry;
import {{PACKAGE}}.common.Retry.RetryException;
import {{PACKAGE}}.common.RetryStrategy;
import {{PACKAGE}}.common.ApiResponse;
import {{PACKAGE}}.action.responses.WrappedResponse;
import {{PACKAGE}}.action.responses.QueryResponse;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.InjectableValues;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Executes generated Action API modules over a shared HTTP transport and resolves page ids/titles.
 */
@Slf4j
public class ActionExecutor implements Closeable, PageIdResolver {

	private final Site site;
	private final HttpTransport transport;
	private final PageCache pageCache;
	private volatile @Nullable ObjectMapper json;
	private final EnumMap<QueryTokensType, String> tokens = new EnumMap<>(QueryTokensType.class);

	/** Creates an executor with its own default connection pool. */
	public ActionExecutor(Site site, String oauthToken) {
		this(site, oauthToken, HttpTransport.defaultClient(), true, Retry.DEFAULT, new PageCache());
	}

	/** Creates an executor with a custom page cache and the default HTTP client. */
	public ActionExecutor(Site site, String oauthToken, PageCache pageCache) {
		this(site, oauthToken, HttpTransport.defaultClient(), true, Retry.DEFAULT, pageCache);
	}

	/** Creates an executor with a custom retry strategy and the default HTTP client. */
	public ActionExecutor(Site site, String oauthToken, RetryStrategy retryStrategy) {
		this(site, oauthToken, HttpTransport.defaultClient(), true, retryStrategy, new PageCache());
	}

	/**
	 * Creates an executor around a caller-supplied client. The client is not
	 * closed by {@link #close()}; close it yourself, or use the four-argument
	 * constructor to transfer ownership.
	 */
	public ActionExecutor(Site site, String oauthToken, CloseableHttpClient client) {
		this(site, oauthToken, client, false, Retry.DEFAULT, new PageCache());
	}

	/**
	 * @param closeClient whether {@link #close()} should close the supplied
	 *     client (use this when the executor owns the client)
	 */
	public ActionExecutor(Site site, String oauthToken,
			CloseableHttpClient client, boolean closeClient) {
		this(site, oauthToken, client, closeClient, Retry.DEFAULT, new PageCache());
	}

	/**
	 * @param retryStrategy retry policy used for API requests
	 * @param pageCache cache for page id/title resolution
	 */
	public ActionExecutor(Site site, String oauthToken,
			CloseableHttpClient client, boolean closeClient,
			RetryStrategy retryStrategy, PageCache pageCache) {
		this(new HttpTransport(site, oauthToken, client, closeClient, retryStrategy), pageCache);
	}

	/** Creates an Action executor over a shared transport. */
	public ActionExecutor(HttpTransport transport, PageCache pageCache) {
		this.transport = Objects.requireNonNull(transport, "transport");
		this.site = transport.site();
		this.pageCache = Objects.requireNonNull(pageCache, "pageCache");
	}

	/**
	 * Returns the shared HTTP transport.
	 */
	public HttpTransport transport() {
		return transport;
	}

	/**
	 * Returns the page title/id cache used by this executor.
	 */
	public PageCache pageCache() {
		return pageCache;
	}

	private ObjectMapper json() {
		var mapper = json;
		if(mapper == null) {
			synchronized(this) {
				mapper = json;
				if(mapper == null) {
					mapper = JsonMapper.builder()
						.injectableValues(new InjectableValues.Std()
							.addValue(Site.class, site))
						.build();
					json = mapper;
				}
			}
		}
		return mapper;
	}


	/** closes the shared transport (and its client when owned) */
	@Override
	public void close() throws IOException {
		transport.close();
	}

	private static final MainFormatModule FORMAT = Json.create()
			.utf8(true)
			.formatversion(JsonFormatversion.V_2);

	/**
	 * Runs an Action API module and returns the strongly typed response declared
	 * by the module. Throws when the generated module has no response class; use
	 * {@link #run(Module, Class)} with a custom DTO instead.
	 */
	public <RESPONSE extends ApiResponse> @Nullable RESPONSE run(Module<RESPONSE> action) throws ApiException {
		var model = action.responseType();
		if(model == null)
			throw new IllegalArgumentException(
				"No response type registered for "+action.getClass().getSimpleName()+"; use run(action, Class)");
		return run(action, model);
	}

	/**
	 * Runs an action with an explicit response type. The type must match the
	 * module's declared response type when it has one, so passing
	 * {@code EditResponse.class} to a query fails immediately instead of
	 * producing a half-empty object.
	 *
	 * <p>Continuation batches are merged structurally as JSON and converted
	 * only once. When the user did not set a module limit, the request uses
	 * {@code limit=max} and follows {@code continue} until the API is done.
	 * When a limit was set, per-request limits are reduced so exactly the
	 * requested number of results is fetched (the server may cap one batch
	 * below the requested total).
	 */
	public <T extends ApiResponse> @Nullable T run(Module<?> action, Class<T> model) throws ApiException {
		Class<?> expected = action.responseType();
		if(expected != null && !expected.isAssignableFrom(model))
			throw new IllegalArgumentException(
				"Action "+action.getClass().getSimpleName()+" returns "+expected.getSimpleName()
					+", not "+model.getSimpleName());

		var res = jsonRequest(action, null, null);
		@Nullable JsonNode merged = res.result;
		try {
			var response = res.response;

			var limited = action.builder().listModules().stream()
				.filter(m -> m.continuationKey() != null && m.requestedLimit() != null)
				.distinct()
				.toList();
			var totals = new HashMap<Module<?>, Long>();
			var cont = response.getContinueMap();
			if(cont != null && !cont.isEmpty()) {
				for(var m : limited)
					totals.merge(m, m.countResults(res.result), Long::sum);
			}

			try {
				while((cont = response.getContinueMap()) != null && !cont.isEmpty()) {
					if(!limited.isEmpty() && allReached(limited, totals, cont))
						break;

					for(var m : limited) {
						var limit = m.requestedLimit();
						if(limit == null)
							continue;
						long total = totals.getOrDefault(m, 0L);
						long remaining = limit - total;
						m.applyLimitOverride(remaining <= 0 ? null : (int) Math.min(remaining, Integer.MAX_VALUE));
					}

					res = jsonRequest(action, null, cont);
					merged = JsonMerge.merge(merged, res.result);
					response = res.response;
					for(var m : limited)
						totals.merge(m, m.countResults(res.result), Long::sum);
				}
			} finally {
				limited.forEach(m -> m.applyLimitOverride(null));
			}

			if(merged == null)
				throw new ApiException("API returned no JSON result");
			var result = json().treeToValue(merged, model);
			if(result == null)
				return null;
			result.validate();
			return result;
		} catch(MismatchedInputException e) {
			throw new ApiException("Failed to parse JSON:\n"+merged, e);
		}
	}

	/** {@inheritDoc} */
	@Override
	public Site getSite() {
		return site;
	}

	/** {@inheritDoc} */
	@Override
	public void cache(PageTitle title, PageId id) {
		pageCache.put(title, id);
	}

	/** creates a title reference (convenience for string callers) */
	public @Nullable PageTitle page(String title) {
		return title == null || title.isBlank() ? null : PageRef.of(site, title);
	}

	/** creates a page id reference bound to this executor's site */
	public @Nullable PageId page(int id) {
		return id <= 0 ? null : PageRef.of(site, id);
	}

	/** creates a reference with whichever of id/title are present */
	public @Nullable PageRef page(@Nullable Integer id, @Nullable String title) {
		return PageRef.create(site, id, title == null ? null : MWTitle.of(title));
	}

	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageTitle page(@Nullable PageTitle title) {
		return title;
	}

	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageTitle page(@Nullable MWTitle title) {
		return title == null ? null : PageRef.of(site, title);
	}

	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageId page(@Nullable PageId id) {
		return id;
	}

	/** {@inheritDoc} */
	@Override
	public synchronized @Nullable PageId resolvePageId(@Nullable PageTitle title) {
		if(title == null)
			return null;
		var cached = pageCache.getPageId(title);
		if(cached != null)
			return cached;
		try {
			var response = run(Query.create().titles(title));
			if(response == null)
				return null;
			var pages = response.getPages();
			if(pages == null || pages.isEmpty())
				return null;
			var page = pages.getFirst();
			if(Boolean.TRUE.equals(page.getMissing()))
				return null;
			var pageRef = page.getPage();
			if(!(pageRef instanceof PageId pageId) || pageId.getId() <= 0)
				return null;
			cache(title, pageId);
			if(pageRef instanceof PageTitle knownTitle)
				cache(knownTitle, pageId);
			return pageId;
		} catch(Exception e) {
			throw new ApiRuntimeException(e);
		}
	}

	/** {@inheritDoc} */
	@Override
	public synchronized @Nullable PageTitle resolveTitle(@Nullable PageId pageid) {
		if(pageid == null)
			return null;
		var cached = pageCache.getTitle(pageid);
		if(cached != null)
			return cached;
		try {
			var response = run(Query.create().titles(pageid));
			if(response == null)
				return null;
			var pages = response.getPages();
			if(pages == null || pages.isEmpty())
				return null;
			var page = pages.getFirst();
			if(Boolean.TRUE.equals(page.getMissing()))
				return null;
			var pageRef = page.getPage();
			if(!(pageRef instanceof PageTitle title))
				return null;
			cache(title, pageid);
			return title;
		} catch(Exception e) {
			throw new ApiRuntimeException(e);
		}
	}

	private static boolean allReached(List<Module<?>> limited,
			Map<Module<?>, Long> totals, Map<String, String> continueMap) {
		for(var m : limited) {
			var key = continuationKey(m, continueMap);
			var limit = m.requestedLimit();
			if(key != null && limit != null && totals.getOrDefault(m, 0L) < limit)
				return false;
		}
		return true;
	}

	/**
	 * The API prefixes generator parameters with {@code g} (e.g.
	 * {@code gapcontinue}), while the module reports its normal prefix
	 * ({@code apcontinue}). Accept both.
	 */
	private static @Nullable String continuationKey(Module<?> module, Map<String, String> continueMap) {
		var key = module.continuationKey();
		if(key == null)
			return null;
		if(continueMap.containsKey(key))
			return key;
		if(continueMap.containsKey("g"+key))
			return "g"+key;
		return null;
	}

	/**
	 * Runs a module and returns both the response envelope and a mapped result.
	 */
	public <T> RequestResult<T> complexRun(Module<?> action, @Nullable String mappedField, JavaType model) throws ApiException {

		var res = jsonRequest(action, mappedField, null);
		try {
			var node = res.result;
			if(node == null)
				throw new ApiException("API returned no JSON result");
			T result = json().treeToValue(node, model);
			return new RequestResult<T>(res.response, result);
		} catch(MismatchedInputException e) {
			throw new ApiException("Failed to parse JSON:\n"+res.result, e);
		}
	}

	private RawRequestResult jsonRequest(Module<?> action, @Nullable String mappedField, @Nullable Map<String, String> continueMap) throws ApiException {
		if(!(action instanceof MainActionModule<?> mainActionModule))
			throw new IllegalArgumentException(
				"Module "+action.getClass().getSimpleName()+" is not a main action");
		if(log.isDebugEnabled()) {
			log.debug(action.toString());
		}

		for(var module : action.builder().listModules()) {
			if(!module.supportedSites().contains(site))
				throw new UnsupportedModuleException(module.getClass().getSimpleName(), site);
		}

		AtomicBoolean forceNewToken = new AtomicBoolean(false);
		Callable<RawRequestResult> act = () -> {
			var request = (action.builder().requiresPost()?ClassicRequestBuilder.post():ClassicRequestBuilder.get())
					.setUri(site.getApiURL());
			transport.applyDefaults(request);
			var main = Main.create().action(mainActionModule)
				.format(FORMAT)
				.errorformat(MainErrorformat.PLAINTEXT);

			main.buildRequest(new Module.RequestContext(this, request, "", forceNewToken.get()));
			forceNewToken.set(false);

			if(continueMap != null) {
				continueMap.forEach(request::addParameter);
			}
			var completeRequest = request.build();

			return transport.send(completeRequest, resp->{


				String content = EntityUtils.toString(resp.getEntity(), StandardCharsets.UTF_8);
				if(resp.getCode()>=300)
					throw new ApiException("Status "+resp.getCode()+", Content:\n"+content);

				var wrapper = json().readValue(content, WrappedResponse.class);

				//print warnings
				var warnings = wrapper.getWarnings();
				if(warnings != null) {
					for(var w:warnings) {
						log.warn(w.getCode()+": "+w.getText());
					}
				}
				//if there are errors we fail
				var errors = wrapper.getErrors();
				if(errors != null && !errors.isEmpty()) {
					if(errors.size() == 1) {
						var err = errors.getFirst();
						throw Exceptions.from(err);
					}
					else {
						throw new ActionExceptions.MultipleExceptions(errors.stream().map(Exceptions::from).toList());
					}
				}
				var mainAction = main.getAction();
				if(mainAction == null)
					throw new ApiException("Request has no main action");
				var resultKey = mappedField;
				if(resultKey == null)
					resultKey = action.responseKey();
				if(resultKey == null)
					resultKey = mainAction.getKey().getJsonValue();
				var result = wrapper.get(resultKey);
				return new RawRequestResult(wrapper, result);
			});
		};

		try {
			var result = transport.execute(act, ctx -> {
				if(ctx.getException() instanceof ApiException aex) {
					var apiError = aex.getApiError();
					if(apiError != null && "badtoken".equals(apiError.getCode())) {
						forceNewToken.set(true);
						ctx.setDoWait(false);
					}
				}
				if(ctx.getException() instanceof MissingPageException) {
					ctx.setRetry(false);
				}
				if(ctx.getException() instanceof UnsupportedParameterException) {
					ctx.setRetry(false);
				}
			});
			if(result == null)
				throw new ApiException("Retry returned no result");
			return result;
		} catch(RetryException e) {
			var cause = e.getCause();
			if(!(cause instanceof MissingPageException)
					&& !(cause instanceof UnsupportedParameterException))
				log.error("Failed API request with retry", e);
			if(cause == null)
				throw e;
			if(cause instanceof ApiException api)
				throw api;
			if(cause instanceof RuntimeException runtime)
				throw runtime;
			if(cause instanceof Error error)
				throw error;
			throw new ApiException(cause);
		} catch(ApiException e) {
			throw e;
		} catch(RuntimeException e) {
			throw e;
		} catch(Exception e) {
			throw new ApiException(e);
		}
	}

	private static record RawRequestResult(WrappedResponse response, @Nullable JsonNode result) {}
	/**
	 * A module run result together with the top-level API envelope.
	 */
	public static record RequestResult<T>(WrappedResponse response, @Nullable T result) {}

	/**
	 * Returns a CSRF token for the given token type, requesting one when needed.
	 */
	public String requestToken(QueryTokensType token, boolean forceNewToken) {
		synchronized(tokens) {
			var value = forceNewToken
					? tokens.compute(token, (a,b)->internalRequestToken(token))
					: tokens.computeIfAbsent(token, a->internalRequestToken(token));
			if(value == null)
				throw new ApiRuntimeException("No token returned for "+token);
			return value;
		}
	}

	private String internalRequestToken(QueryTokensType token) {
			try {
				var resp = jsonRequest(
						Query.create()
							.meta(QueryTokens.create()
									.type(token)
							),
						null,
						null
					);

				var node = resp.result;
				if(node == null)
					throw new ApiException("Token request returned no JSON result");
				var response = json().treeToValue(node, QueryResponse.class);
				if(response == null)
					throw new ApiException("Token request returned no response");
				var tokens = response.getTokens();
				if(tokens == null)
					throw new ApiException("Token request returned no token map");
				var value = tokens.get(token.getJsonValue()+"token");
				if(value == null)
					throw new ApiException("Token request returned no token");
				return value;
			} catch(Exception e) {
				throw new ApiRuntimeException(e);
			}
	}

	/**
	 * Thrown when a module is not supported on the target site.
	 */
	@Getter
	public static class UnsupportedModuleException extends ApiRuntimeException {
		private final String module;
		private final Site site;

		/**
		 * Thrown when a module is not supported on the target site.
		 */
		public UnsupportedModuleException(String module, Site site) {
			super("Module "+module+" is not supported by site "+site);
			this.module = module;
			this.site = site;
		}
	}

	/**
	 * Thrown when a parameter or value is not supported on the target site.
	 */
	@Getter
	public static class UnsupportedParameterException extends ApiRuntimeException {
		private final String parameter;
		private final Site site;

		/**
		 * Thrown when a parameter or value is not supported on the target site.
		 */
		public UnsupportedParameterException(String parameter, Site site) {
			super("Parameter "+parameter+" is not supported by site "+site);
			this.parameter = parameter;
			this.site = site;
		}
	}
}
