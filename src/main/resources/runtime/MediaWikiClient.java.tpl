package {{PACKAGE}};

import java.io.Closeable;
import java.io.IOException;

import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.action.ActionClient;
import {{PACKAGE}}.action.ActionExecutor;
import {{PACKAGE}}.action.ActionExecutor.RequestResult;
import {{PACKAGE}}.action.modules.Edit;
import {{PACKAGE}}.action.modules.Parse;
import {{PACKAGE}}.action.modules.Query;
import {{PACKAGE}}.action.parameters.EditContentmodel;
import {{PACKAGE}}.action.common.Module;
import {{PACKAGE}}.action.parameters.ParseProp;
import {{PACKAGE}}.action.parameters.QueryProp.QueryPropModule;
import {{PACKAGE}}.action.responses.EditResponse;
import {{PACKAGE}}.action.responses.Page;
import {{PACKAGE}}.action.responses.ParseResponse;
import {{PACKAGE}}.action.responses.QueryResponse;
import {{PACKAGE}}.common.ApiResponse;
import {{PACKAGE}}.common.Exceptions.ApiException;
import {{PACKAGE}}.common.HttpTransport;
import {{PACKAGE}}.common.Retry;
import {{PACKAGE}}.common.RetryStrategy;
import {{PACKAGE}}.common.pageref.MWTitle;
import {{PACKAGE}}.common.pageref.PageCache;
import {{PACKAGE}}.common.pageref.PageId;
import {{PACKAGE}}.common.pageref.PageIdResolver;
import {{PACKAGE}}.common.pageref.PageRef;
import {{PACKAGE}}.common.pageref.MWRef;
import {{PACKAGE}}.common.pageref.PageTitle;
import {{PACKAGE}}.rest.RestClient;
import {{PACKAGE}}.rest.RestExecutor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JavaType;

/**
 * Shared high-level MediaWiki client facade combining the Action and REST APIs.
 */
@Slf4j
public class MediaWikiClient implements Closeable, PageIdResolver {

	@Getter
	private final Site site;
	private final HttpTransport transport;
	private final ActionExecutor actionExecutor;
	private final ActionClient action;
	private final RestClient rest;

	/** Creates a client with its own default HTTP connection pool. */
	public MediaWikiClient(Site site, String oauthToken) {
		this(site, new HttpTransport(site, oauthToken,
			HttpTransport.defaultClient(), true, Retry.DEFAULT), new PageCache());
	}

	/** Creates a client with a custom retry strategy. */
	public MediaWikiClient(Site site, String oauthToken,
			RetryStrategy retryStrategy) {
		this(site, new HttpTransport(site, oauthToken,
			HttpTransport.defaultClient(), true, retryStrategy), new PageCache());
	}

	/** Creates a client with a custom page cache. */
	public MediaWikiClient(Site site, String oauthToken,
			PageCache pageCache) {
		this(site, new HttpTransport(site, oauthToken,
			HttpTransport.defaultClient(), true, Retry.DEFAULT), pageCache);
	}

	/**
	 * Uses a caller-supplied HTTP client, e.g. one configured with custom
	 * timeouts, proxy or pool settings. The supplied client is not closed by
	 * {@link #close()}.
	 */
	public MediaWikiClient(Site site, String oauthToken,
			CloseableHttpClient client) {
		this(site, oauthToken, client, false);
	}

	/**
	 * @param closeClient whether {@link #close()} should close the supplied
	 *     client (use this when the client is owned by this object)
	 */
	public MediaWikiClient(Site site, String oauthToken,
			CloseableHttpClient client, boolean closeClient) {
		this(site, new HttpTransport(site, oauthToken,
			client, closeClient, Retry.DEFAULT), new PageCache());
	}

	/**
	 * @param closeClient whether {@link #close()} should close the supplied
	 *     client
	 * @param retryStrategy retry policy used for API requests
	 * @param pageCache cache for page id/title resolution
	 */
	public MediaWikiClient(Site site, String oauthToken,
			CloseableHttpClient client, boolean closeClient,
			RetryStrategy retryStrategy, PageCache pageCache) {
		this(site, new HttpTransport(site, oauthToken,
			client, closeClient, retryStrategy), pageCache);
	}

	private MediaWikiClient(Site site,
			HttpTransport transport, PageCache pageCache) {
		this.site = site;
		this.transport = transport;
		this.actionExecutor = new ActionExecutor(transport, pageCache);
		this.action = new ActionClient(actionExecutor);
		this.rest = new RestClient(new RestExecutor(transport));
	}

	/** Wraps an already configured Action executor; {@link #close()} closes it too. */
	public MediaWikiClient(ActionExecutor executor) {
		this.site = executor.transport().site();
		this.transport = executor.transport();
		this.actionExecutor = executor;
		this.action = new ActionClient(executor);
		this.rest = new RestClient(new RestExecutor(transport));
	}

	/** {@inheritDoc} */
	@Override
	public void close() throws IOException {
		actionExecutor.close();
	}

	/**
	 * Returns the shared HTTP transport.
	 */
	public HttpTransport transport() {
		return transport;
	}

	/** Action API facade. */
	public ActionClient action() {
		return action;
	}

	/** REST API facade. */
	public RestClient rest() {
		return rest;
	}

	/** {@inheritDoc} */
	@Override
	public @Nullable PageId resolvePageId(@Nullable PageTitle title) {
		return actionExecutor.resolvePageId(title);
	}

	/** {@inheritDoc} */
	@Override
	public @Nullable PageTitle resolveTitle(@Nullable PageId pageid) {
		return actionExecutor.resolveTitle(pageid);
	}

	/** {@inheritDoc} */
	@Override
	public void cache(PageTitle title, PageId id) {
		actionExecutor.cache(title, id);
	}

	// Convenience delegates retained on the shared facade.
	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageTitle page(String title) {
		return action.page(title);
	}

	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageId page(int id) {
		return action.page(id);
	}

	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageRef page(@Nullable Integer id, @Nullable String title) {
		return action.page(id, title);
	}

	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageTitle page(@Nullable PageTitle title) {
		return action.page(title);
	}

	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageTitle page(@Nullable MWTitle title) {
		return action.page(title);
	}

	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageId page(@Nullable PageId id) {
		return action.page(id);
	}

	/**
	 * Fetches the raw wikitext of a page.
	 */
	public @Nullable String getWikitext(MWRef page) throws ApiException {
		return action.getWikitext(page);
	}

	/**
	 * Checks whether a page exists.
	 */
	public boolean exists(MWRef page) throws ApiException {
		return action.exists(page);
	}

	/**
	 * Queries page properties for a page.
	 */
	public Page getPageProperties(MWRef page, QueryPropModule... props) throws ApiException {
		return action.getPageProperties(page, props);
	}

	/**
	 * Edits a page and returns the edit response.
	 */
	public @Nullable EditResponse edit(MWRef page, String content, String reason) throws ApiException {
		return action.edit(page, content, reason);
	}

	/**
	 * Edits a page and returns the edit response.
	 */
	public @Nullable EditResponse edit(MWRef page, String content, String reason,
			@Nullable EditContentmodel contentModel) throws ApiException {
		return action.edit(page, content, reason, contentModel);
	}

	/**
	 * Runs an Action API module and returns its typed response.
	 */
	public <T extends ApiResponse> @Nullable T run(Module<?> action, Class<T> type) throws ApiException {
		return this.action.run(action, type);
	}

	/**
	 * Runs an Action API module and returns its typed response.
	 */
	public <RESPONSE extends ApiResponse> @Nullable RESPONSE run(Module<RESPONSE> action) throws ApiException {
		return this.action.run(action);
	}

	/**
	 * Runs a module and returns both the response envelope and a mapped result.
	 */
	public <T> RequestResult<T> complexRun(Module<?> action, String mappedField, JavaType type) throws ApiException {
		return this.action.complexRun(action, mappedField, type);
	}
}
