package {{PACKAGE}};

import java.io.Closeable;
import java.io.IOException;

import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;

import {{PACKAGE}}.{{PREFIX}}Site;
import {{PACKAGE}}.action.{{PREFIX}}ActionClient;
import {{PACKAGE}}.action.{{PREFIX}}ActionExecutor;
import {{PACKAGE}}.action.{{PREFIX}}ActionExecutor.RequestResult;
import {{PACKAGE}}.action.modules.{{PREFIX}}Edit;
import {{PACKAGE}}.action.modules.{{PREFIX}}Parse;
import {{PACKAGE}}.action.modules.{{PREFIX}}Query;
import {{PACKAGE}}.action.parameters.{{PREFIX}}EditContentmodel;
import {{PACKAGE}}.action.parameters.{{PREFIX}}MainAction.{{PREFIX}}MainActionModule;
import {{PACKAGE}}.action.parameters.{{PREFIX}}MainAction.{{PREFIX}}ResponseAction;
import {{PACKAGE}}.action.parameters.{{PREFIX}}ParseProp;
import {{PACKAGE}}.action.parameters.{{PREFIX}}QueryProp.{{PREFIX}}QueryPropModule;
import {{PACKAGE}}.action.responses.{{PREFIX}}EditResponse;
import {{PACKAGE}}.action.responses.{{PREFIX}}Page;
import {{PACKAGE}}.action.responses.{{PREFIX}}ParseResponse;
import {{PACKAGE}}.action.responses.{{PREFIX}}QueryResponse;
import {{PACKAGE}}.common.{{PREFIX}}ApiResponse;
import {{PACKAGE}}.common.{{PREFIX}}ContainsPageRef;
import {{PACKAGE}}.common.{{PREFIX}}Exceptions.{{PREFIX}}MissingPageException;
import {{PACKAGE}}.common.{{PREFIX}}HttpTransport;
import {{PACKAGE}}.common.{{PREFIX}}NS;
import {{PACKAGE}}.common.{{PREFIX}}PageCache;
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import {{PACKAGE}}.common.{{PREFIX}}PageRefCreator;
import {{PACKAGE}}.common.{{PREFIX}}PageTitle;
import {{PACKAGE}}.common.{{PREFIX}}Retry;
import {{PACKAGE}}.common.{{PREFIX}}RetryStrategy;
import {{PACKAGE}}.rest.{{PREFIX}}RestClient;
import {{PACKAGE}}.rest.{{PREFIX}}RestExecutor;
import lombok.Getter;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JavaType;

@Slf4j
public class {{PREFIX}}MediaWikiClient implements Closeable, {{PREFIX}}PageRefCreator {

	@Getter
	private final String botname;
	@Getter
	private final {{PREFIX}}Site site;
	private final {{PREFIX}}HttpTransport transport;
	private final {{PREFIX}}ActionExecutor actionExecutor;
	private final {{PREFIX}}ActionClient action;
	private final {{PREFIX}}RestClient rest;

	/** Creates a client with its own default HTTP connection pool. */
	public {{PREFIX}}MediaWikiClient({{PREFIX}}Site site, String botname, String oauthToken) {
		this(botname, site, new {{PREFIX}}HttpTransport(site, oauthToken,
			{{PREFIX}}HttpTransport.defaultClient(), true, {{PREFIX}}Retry.DEFAULT), new {{PREFIX}}PageCache());
	}

	/** Creates a client with a custom retry strategy. */
	public {{PREFIX}}MediaWikiClient({{PREFIX}}Site site, String botname, String oauthToken,
			{{PREFIX}}RetryStrategy retryStrategy) {
		this(botname, site, new {{PREFIX}}HttpTransport(site, oauthToken,
			{{PREFIX}}HttpTransport.defaultClient(), true, retryStrategy), new {{PREFIX}}PageCache());
	}

	/** Creates a client with a custom page cache. */
	public {{PREFIX}}MediaWikiClient({{PREFIX}}Site site, String botname, String oauthToken,
			{{PREFIX}}PageCache pageCache) {
		this(botname, site, new {{PREFIX}}HttpTransport(site, oauthToken,
			{{PREFIX}}HttpTransport.defaultClient(), true, {{PREFIX}}Retry.DEFAULT), pageCache);
	}

	/**
	 * Uses a caller-supplied HTTP client, e.g. one configured with custom
	 * timeouts, proxy or pool settings. The supplied client is not closed by
	 * {@link #close()}.
	 */
	public {{PREFIX}}MediaWikiClient({{PREFIX}}Site site, String botname, String oauthToken,
			CloseableHttpClient client) {
		this(site, botname, oauthToken, client, false);
	}

	/**
	 * @param closeClient whether {@link #close()} should close the supplied
	 *     client (use this when the client is owned by this object)
	 */
	public {{PREFIX}}MediaWikiClient({{PREFIX}}Site site, String botname, String oauthToken,
			CloseableHttpClient client, boolean closeClient) {
		this(botname, site, new {{PREFIX}}HttpTransport(site, oauthToken,
			client, closeClient, {{PREFIX}}Retry.DEFAULT), new {{PREFIX}}PageCache());
	}

	/**
	 * @param closeClient whether {@link #close()} should close the supplied
	 *     client
	 * @param retryStrategy retry policy used for API requests
	 * @param pageCache cache for page id/title resolution
	 */
	public {{PREFIX}}MediaWikiClient({{PREFIX}}Site site, String botname, String oauthToken,
			CloseableHttpClient client, boolean closeClient,
			{{PREFIX}}RetryStrategy retryStrategy, {{PREFIX}}PageCache pageCache) {
		this(botname, site, new {{PREFIX}}HttpTransport(site, oauthToken,
			client, closeClient, retryStrategy), pageCache);
	}

	private {{PREFIX}}MediaWikiClient(String botname, {{PREFIX}}Site site,
			{{PREFIX}}HttpTransport transport, {{PREFIX}}PageCache pageCache) {
		this.botname = botname;
		this.site = site;
		this.transport = transport;
		this.actionExecutor = new {{PREFIX}}ActionExecutor(transport, pageCache);
		this.action = new {{PREFIX}}ActionClient(botname, actionExecutor);
		this.rest = new {{PREFIX}}RestClient(new {{PREFIX}}RestExecutor(transport));
	}

	/** Wraps an already configured Action executor; {@link #close()} closes it too. */
	public {{PREFIX}}MediaWikiClient(String botname, {{PREFIX}}ActionExecutor executor) {
		this.botname = botname;
		this.site = executor.transport().site();
		this.transport = executor.transport();
		this.actionExecutor = executor;
		this.action = new {{PREFIX}}ActionClient(botname, executor);
		this.rest = new {{PREFIX}}RestClient(new {{PREFIX}}RestExecutor(transport));
	}

	@Override
	public void close() throws IOException {
		actionExecutor.close();
	}

	public {{PREFIX}}HttpTransport transport() {
		return transport;
	}

	/** Action API facade. */
	public {{PREFIX}}ActionClient action() {
		return action;
	}

	/** REST API facade. */
	public {{PREFIX}}RestClient rest() {
		return rest;
	}

	// Convenience delegates retained on the shared facade.
	public @Nullable {{PREFIX}}PageRef page(String title) {
		return action.page(title);
	}

	public @Nullable {{PREFIX}}PageRef page(int id) {
		return action.page(id);
	}

	public @Nullable {{PREFIX}}PageRef page(@Nullable Integer id, @Nullable String title) {
		return action.page(id, title);
	}

	public @Nullable {{PREFIX}}PageRef page(@Nullable {{PREFIX}}PageTitle title) {
		return action.page(title);
	}

	@Override
	public {{PREFIX}}PageRef createPageRef(int pageid, @NonNull String title) {
		return action.createPageRef(pageid, title);
	}

	@Override
	public {{PREFIX}}PageRef createPageRef(int pageid, @NonNull {{PREFIX}}PageTitle title) {
		return action.createPageRef(pageid, title);
	}

	@Override
	public {{PREFIX}}PageRef createPageRef(@NonNull String title) {
		return action.createPageRef(title);
	}

	@Override
	public {{PREFIX}}PageRef createPageRef(int pageid) {
		return action.createPageRef(pageid);
	}

	@Override
	public {{PREFIX}}PageRef createPageRef(@NonNull {{PREFIX}}PageTitle title) {
		return action.createPageRef(title);
	}

	@Override
	public {{PREFIX}}PageRef createPageRef(@NonNull {{PREFIX}}NS ns, @NonNull String name) {
		return action.createPageRef(ns, name);
	}

	public @Nullable String getWikitext({{PREFIX}}ContainsPageRef page) throws {{PREFIX}}MissingPageException {
		return action.getWikitext(page);
	}

	public boolean exists({{PREFIX}}ContainsPageRef page) {
		return action.exists(page);
	}

	public {{PREFIX}}Page getPageProperties({{PREFIX}}ContainsPageRef page, {{PREFIX}}QueryPropModule... props) {
		return action.getPageProperties(page, props);
	}

	public @Nullable {{PREFIX}}EditResponse edit({{PREFIX}}ContainsPageRef page, String content, String reason) {
		return action.edit(page, content, reason);
	}

	public @Nullable {{PREFIX}}EditResponse edit({{PREFIX}}ContainsPageRef page, String content, String reason,
			@Nullable {{PREFIX}}EditContentmodel contentModel) {
		return action.edit(page, content, reason, contentModel);
	}

	public <T extends {{PREFIX}}ApiResponse> @Nullable T run({{PREFIX}}MainActionModule action, Class<T> type) {
		return this.action.run(action, type);
	}

	public <T extends {{PREFIX}}ApiResponse> @Nullable T run({{PREFIX}}MainActionModule action) {
		return this.action.run(action);
	}

	public <T extends {{PREFIX}}ApiResponse> @Nullable T run({{PREFIX}}ResponseAction<T> action) {
		return this.action.run(action);
	}

	public <T> RequestResult<T> complexRun({{PREFIX}}MainActionModule action, String mappedField, JavaType type) {
		return this.action.complexRun(action, mappedField, type);
	}
}
