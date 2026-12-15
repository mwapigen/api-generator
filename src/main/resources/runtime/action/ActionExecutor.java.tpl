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

import {{PACKAGE}}.{{PREFIX}}Site;
import {{PACKAGE}}.action.modules.{{PREFIX}}Json;
import {{PACKAGE}}.action.modules.{{PREFIX}}Main;
import {{PACKAGE}}.action.modules.{{PREFIX}}Query;
import {{PACKAGE}}.action.modules.{{PREFIX}}QueryTokens;
import {{PACKAGE}}.action.parameters.{{PREFIX}}JsonFormatversion;
import {{PACKAGE}}.action.parameters.{{PREFIX}}MainAction.{{PREFIX}}MainActionModule;
import {{PACKAGE}}.action.parameters.{{PREFIX}}MainAction.{{PREFIX}}ResponseAction;
import {{PACKAGE}}.action.parameters.{{PREFIX}}MainErrorformat;
import {{PACKAGE}}.action.parameters.{{PREFIX}}MainFormat.{{PREFIX}}MainFormatModule;
import {{PACKAGE}}.action.parameters.{{PREFIX}}QueryTokensType;
import {{PACKAGE}}.common.{{PREFIX}}Exceptions;
import {{PACKAGE}}.action.common.{{PREFIX}}ActionExceptions;
import {{PACKAGE}}.common.{{PREFIX}}Exceptions.{{PREFIX}}ApiException;
import {{PACKAGE}}.common.{{PREFIX}}Exceptions.{{PREFIX}}MissingPageException;
import {{PACKAGE}}.common.{{PREFIX}}Exceptions.{{PREFIX}}ApiRuntimeException;
import {{PACKAGE}}.action.common.{{PREFIX}}JsonMerge;
import {{PACKAGE}}.action.common.{{PREFIX}}Module;
import {{PACKAGE}}.common.{{PREFIX}}HttpTransport;
import {{PACKAGE}}.common.{{PREFIX}}PageCache;
import {{PACKAGE}}.common.{{PREFIX}}PageIdResolver;
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import {{PACKAGE}}.common.{{PREFIX}}PageTitle;
import {{PACKAGE}}.common.{{PREFIX}}Retry;
import {{PACKAGE}}.common.{{PREFIX}}Retry.RetryException;
import {{PACKAGE}}.common.{{PREFIX}}RetryStrategy;
import {{PACKAGE}}.common.{{PREFIX}}ApiResponse;
import {{PACKAGE}}.action.responses.{{PREFIX}}WrappedResponse;
import {{PACKAGE}}.action.responses.{{PREFIX}}QueryResponse;
import lombok.Getter;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.InjectableValues;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
public class {{PREFIX}}ActionExecutor implements Closeable, {{PREFIX}}PageIdResolver {

	private final {{PREFIX}}Site site;
	private final {{PREFIX}}HttpTransport transport;
	private final {{PREFIX}}PageCache pageCache;
	private volatile @Nullable ObjectMapper json;
	private final EnumMap<{{PREFIX}}QueryTokensType, String> tokens = new EnumMap<>({{PREFIX}}QueryTokensType.class);

	/** Creates an executor with its own default connection pool. */
	public {{PREFIX}}ActionExecutor({{PREFIX}}Site site, String oauthToken) {
		this(site, oauthToken, {{PREFIX}}HttpTransport.defaultClient(), true, {{PREFIX}}Retry.DEFAULT, new {{PREFIX}}PageCache());
	}

	/** Creates an executor with a custom page cache and the default HTTP client. */
	public {{PREFIX}}ActionExecutor({{PREFIX}}Site site, String oauthToken, {{PREFIX}}PageCache pageCache) {
		this(site, oauthToken, {{PREFIX}}HttpTransport.defaultClient(), true, {{PREFIX}}Retry.DEFAULT, pageCache);
	}

	/** Creates an executor with a custom retry strategy and the default HTTP client. */
	public {{PREFIX}}ActionExecutor({{PREFIX}}Site site, String oauthToken, {{PREFIX}}RetryStrategy retryStrategy) {
		this(site, oauthToken, {{PREFIX}}HttpTransport.defaultClient(), true, retryStrategy, new {{PREFIX}}PageCache());
	}

	/**
	 * Creates an executor around a caller-supplied client. The client is not
	 * closed by {@link #close()}; close it yourself, or use the four-argument
	 * constructor to transfer ownership.
	 */
	public {{PREFIX}}ActionExecutor({{PREFIX}}Site site, String oauthToken, CloseableHttpClient client) {
		this(site, oauthToken, client, false, {{PREFIX}}Retry.DEFAULT, new {{PREFIX}}PageCache());
	}

	/**
	 * @param closeClient whether {@link #close()} should close the supplied
	 *     client (use this when the executor owns the client)
	 */
	public {{PREFIX}}ActionExecutor({{PREFIX}}Site site, String oauthToken,
			CloseableHttpClient client, boolean closeClient) {
		this(site, oauthToken, client, closeClient, {{PREFIX}}Retry.DEFAULT, new {{PREFIX}}PageCache());
	}

	/**
	 * @param retryStrategy retry policy used for API requests
	 * @param pageCache cache for page id/title resolution
	 */
	public {{PREFIX}}ActionExecutor({{PREFIX}}Site site, String oauthToken,
			CloseableHttpClient client, boolean closeClient,
			{{PREFIX}}RetryStrategy retryStrategy, {{PREFIX}}PageCache pageCache) {
		this(new {{PREFIX}}HttpTransport(site, oauthToken, client, closeClient, retryStrategy), pageCache);
	}

	/** Creates an Action executor over a shared transport. */
	public {{PREFIX}}ActionExecutor({{PREFIX}}HttpTransport transport, {{PREFIX}}PageCache pageCache) {
		this.transport = Objects.requireNonNull(transport, "transport");
		this.site = transport.site();
		this.pageCache = Objects.requireNonNull(pageCache, "pageCache");
	}

	public {{PREFIX}}HttpTransport transport() {
		return transport;
	}

	public {{PREFIX}}PageCache pageCache() {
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
							.addValue({{PREFIX}}PageIdResolver.class, this))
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

	private static final {{PREFIX}}MainFormatModule FORMAT = {{PREFIX}}Json.create()
			.utf8(true)
			.formatversion({{PREFIX}}JsonFormatversion.V_2);

	/**
	 * Runs an action and returns the response type the module declares. Throws
	 * when the generated module has no response class; use
	 * {@link #run({{PACKAGE}}.parameters.{{PREFIX}}MainAction.{{PREFIX}}MainActionModule, Class)}
	 * with a custom DTO instead.
	 */
	public <T extends {{PREFIX}}ApiResponse> @Nullable T run({{PREFIX}}ResponseAction<T> action) {
		return run(action, action.responseType());
	}

	public <T extends {{PREFIX}}ApiResponse> @Nullable T run({{PREFIX}}MainActionModule action) {
		@SuppressWarnings("unchecked")
		Class<T> model = (Class<T>) action.responseType();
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
	@SneakyThrows
	public <T extends {{PREFIX}}ApiResponse> @Nullable T run({{PREFIX}}MainActionModule action, Class<T> model) {
		var expected = action.responseType();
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
			var totals = new HashMap<{{PREFIX}}Module, Long>();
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
					merged = {{PREFIX}}JsonMerge.merge(merged, res.result);
					response = res.response;
					for(var m : limited)
						totals.merge(m, m.countResults(res.result), Long::sum);
				}
			} finally {
				limited.forEach(m -> m.applyLimitOverride(null));
			}

			if(merged == null)
				throw new {{PREFIX}}ApiException("API returned no JSON result");
			var result = json().treeToValue(merged, model);
			if(result == null)
				return null;
			result.validate();
			return result;
		} catch(MismatchedInputException e) {
			throw new {{PREFIX}}ApiException("Failed to parse JSON:\n"+merged, e);
		}
	}

	@Override
	public {{PREFIX}}Site getSite() {
		return site;
	}

	@Override
	public void cache({{PREFIX}}PageTitle title, int id) {
		pageCache.put(title, id);
	}

	/** a title-only page reference bound to this executor's site */
	public @Nullable {{PREFIX}}PageRef page(String title) {
		return createPageRef(title);
	}

	/** an id-only page reference bound to this executor's site */
	public @Nullable {{PREFIX}}PageRef page(int id) {
		return createPageRef(id);
	}

	/** a page reference with whichever of id/title are present */
	public @Nullable {{PREFIX}}PageRef page(@Nullable Integer id, @Nullable String title) {
		return createPageRef(id, title);
	}

	public @Nullable {{PREFIX}}PageRef page(@Nullable {{PREFIX}}PageTitle title) {
		return createPageRef(title);
	}

	@Override
	public synchronized @Nullable Integer resolvePageId(@Nullable {{PREFIX}}PageTitle title) {
		if(title == null)
			return null;
		var cached = pageCache.getPageId(title);
		if(cached != null)
			return cached;
		try {
			var ref = createPageRef(title);
			if(ref == null)
				return null;
			var response = run({{PREFIX}}Query.create().titles(ref), {{PREFIX}}QueryResponse.class);
			if(response == null)
				return null;
			var pages = response.getPages();
			if(pages == null || pages.isEmpty())
				return null;
			var page = pages.getFirst();
			if(Boolean.TRUE.equals(page.getMissing()))
				return null;
			var id = page.getPageid();
			if(id == null || id <= 0)
				return null;
			var pageRef = page.getPage();
			var knownTitle = pageRef == null ? null : pageRef.getKnownTitle();
			cache(title, id);
			if(knownTitle != null)
				cache(knownTitle, id);
			return id;
		} catch(Exception e) {
			throw new {{PREFIX}}ApiRuntimeException(e);
		}
	}

	@Override
	public synchronized @Nullable {{PREFIX}}PageTitle resolveTitle(int pageid) {
		var cached = pageCache.getTitle(pageid);
		if(cached != null)
			return cached;
		try {
			var ref = createPageRef(pageid);
			if(ref == null)
				return null;
			var response = run({{PREFIX}}Query.create().titles(ref), {{PREFIX}}QueryResponse.class);
			if(response == null)
				return null;
			var pages = response.getPages();
			if(pages == null || pages.isEmpty())
				return null;
			var page = pages.getFirst();
			if(Boolean.TRUE.equals(page.getMissing()))
				return null;
			var pageRef = page.getPage();
			if(pageRef == null)
				return null;
			var title = pageRef.getKnownTitle();
			if(title != null)
				cache(title, pageid);
			return title;
		} catch(Exception e) {
			throw new {{PREFIX}}ApiRuntimeException(e);
		}
	}

	private static boolean allReached(List<{{PREFIX}}Module> limited,
			Map<{{PREFIX}}Module, Long> totals, Map<String, String> continueMap) {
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
	private static @Nullable String continuationKey({{PREFIX}}Module module, Map<String, String> continueMap) {
		var key = module.continuationKey();
		if(key == null)
			return null;
		if(continueMap.containsKey(key))
			return key;
		if(continueMap.containsKey("g"+key))
			return "g"+key;
		return null;
	}

	@SneakyThrows
	public <T> RequestResult<T> complexRun({{PREFIX}}MainActionModule action, @Nullable String mappedField, JavaType model) {

		var res = jsonRequest(action, mappedField, null);
		try {
			var node = res.result;
			if(node == null)
				throw new {{PREFIX}}ApiException("API returned no JSON result");
			T result = json().treeToValue(node, model);
			return new RequestResult<T>(res.response, result);
		} catch(MismatchedInputException e) {
			throw new {{PREFIX}}ApiException("Failed to parse JSON:\n"+res.result, e);
		}
	}

	@SneakyThrows
	private RawRequestResult jsonRequest({{PREFIX}}MainActionModule action, @Nullable String mappedField, @Nullable Map<String, String> continueMap) {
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
			var main ={{PREFIX}}Main.create().action(action)
				.format(FORMAT)
				.errorformat({{PREFIX}}MainErrorformat.PLAINTEXT);

			main.buildRequest(new {{PREFIX}}Module.RequestContext(this, request, "", forceNewToken.get()));
			forceNewToken.set(false);

			if(continueMap != null) {
				continueMap.forEach(request::addParameter);
			}
			var completeRequest = request.build();

			return transport.send(completeRequest, resp->{


				String content = EntityUtils.toString(resp.getEntity(), StandardCharsets.UTF_8);
				if(resp.getCode()>=300)
					throw new {{PREFIX}}ApiException("Status "+resp.getCode()+", Content:\n"+content);

				var wrapper = json().readValue(content, {{PREFIX}}WrappedResponse.class);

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
						throw {{PREFIX}}Exceptions.from(err);
					}
					else {
						throw new {{PREFIX}}ActionExceptions.{{PREFIX}}MultipleExceptions(errors.stream().map({{PREFIX}}Exceptions::from).toList());
					}
				}
				var mainAction = main.getAction();
				if(mainAction == null)
					throw new {{PREFIX}}ApiException("Request has no main action");
				var result = wrapper.get(mappedField==null?mainAction.getKey().getJsonValue():mappedField);
				return new RawRequestResult(wrapper, result);
			});
		};

		try {
			var result = transport.execute(act, ctx -> {
				if(ctx.getException() instanceof {{PREFIX}}ApiException aex) {
					var apiError = aex.getApiError();
					if(apiError != null && "badtoken".equals(apiError.getCode())) {
						forceNewToken.set(true);
						ctx.setDoWait(false);
					}
				}
				if(ctx.getException() instanceof {{PREFIX}}MissingPageException) {
					ctx.setRetry(false);
				}
				if(ctx.getException() instanceof UnsupportedParameterException) {
					ctx.setRetry(false);
				}
			});
			if(result == null)
				throw new {{PREFIX}}ApiException("Retry returned no result");
			return result;
		} catch(RetryException e) {
			var cause = e.getCause();
			if(!(cause instanceof {{PREFIX}}MissingPageException)
					&& !(cause instanceof UnsupportedParameterException))
				log.error("Failed API request with retry", e);
			if(cause == null)
				throw e;
			throw cause;
		}
	}

	private static record RawRequestResult({{PREFIX}}WrappedResponse response, @Nullable JsonNode result) {}
	public static record RequestResult<T>({{PREFIX}}WrappedResponse response, @Nullable T result) {}

	public String requestToken({{PREFIX}}QueryTokensType token, boolean forceNewToken) {
		synchronized(tokens) {
			var value = forceNewToken
					? tokens.compute(token, (a,b)->internalRequestToken(token))
					: tokens.computeIfAbsent(token, a->internalRequestToken(token));
			if(value == null)
				throw new {{PREFIX}}ApiRuntimeException("No token returned for "+token);
			return value;
		}
	}

	private String internalRequestToken({{PREFIX}}QueryTokensType token) {
			try {
				var resp = jsonRequest(
						{{PREFIX}}Query.create()
							.meta({{PREFIX}}QueryTokens.create()
									.type(token)
							),
						null,
						null
					);

				var node = resp.result;
				if(node == null)
					throw new {{PREFIX}}ApiException("Token request returned no JSON result");
				var response = json().treeToValue(node, {{PREFIX}}QueryResponse.class);
				if(response == null)
					throw new {{PREFIX}}ApiException("Token request returned no response");
				var tokens = response.getTokens();
				if(tokens == null)
					throw new {{PREFIX}}ApiException("Token request returned no token map");
				var value = tokens.get(token.getJsonValue()+"token");
				if(value == null)
					throw new {{PREFIX}}ApiException("Token request returned no token");
				return value;
			} catch(Exception e) {
				throw new {{PREFIX}}ApiRuntimeException(e);
			}
	}

	@Getter
	public static class UnsupportedModuleException extends {{PREFIX}}ApiRuntimeException {
		private final String module;
		private final {{PREFIX}}Site site;

		public UnsupportedModuleException(String module, {{PREFIX}}Site site) {
			super("Module "+module+" is not supported by site "+site);
			this.module = module;
			this.site = site;
		}
	}

	@Getter
	public static class UnsupportedParameterException extends {{PREFIX}}ApiRuntimeException {
		private final String parameter;
		private final {{PREFIX}}Site site;

		public UnsupportedParameterException(String parameter, {{PREFIX}}Site site) {
			super("Parameter "+parameter+" is not supported by site "+site);
			this.parameter = parameter;
			this.site = site;
		}
	}
}
