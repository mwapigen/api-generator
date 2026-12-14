package {{PACKAGE}};

import java.io.Closeable;
import java.io.IOException;

import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;

import {{PACKAGE}}.{{PREFIX}}Site;
import {{PACKAGE}}.{{PREFIX}}ApiExecutor.RequestResult;
import {{PACKAGE}}.modules.{{PREFIX}}Edit;
import {{PACKAGE}}.modules.{{PREFIX}}Parse;
import {{PACKAGE}}.modules.{{PREFIX}}Query;
import {{PACKAGE}}.parameters.{{PREFIX}}EditContentmodel;
import {{PACKAGE}}.parameters.{{PREFIX}}MainAction.{{PREFIX}}MainActionModule;
import {{PACKAGE}}.parameters.{{PREFIX}}MainAction.{{PREFIX}}ResponseAction;
import {{PACKAGE}}.parameters.{{PREFIX}}ParseProp;
import {{PACKAGE}}.parameters.{{PREFIX}}QueryProp.{{PREFIX}}QueryPropModule;
import {{PACKAGE}}.common.{{PREFIX}}Exceptions.{{PREFIX}}MissingPageException;
import {{PACKAGE}}.common.{{PREFIX}}ContainsPageRef;
import {{PACKAGE}}.responses.{{PREFIX}}ApiResponse;
import {{PACKAGE}}.responses.{{PREFIX}}EditResponse;
import {{PACKAGE}}.responses.{{PREFIX}}Page;
import {{PACKAGE}}.responses.{{PREFIX}}ParseResponse;
import {{PACKAGE}}.common.{{PREFIX}}NS;
import {{PACKAGE}}.common.{{PREFIX}}PageCache;
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import {{PACKAGE}}.common.{{PREFIX}}PageTitle;
import {{PACKAGE}}.common.{{PREFIX}}RetryStrategy;
import {{PACKAGE}}.responses.{{PREFIX}}QueryResponse;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JavaType;

@Slf4j
public class {{PREFIX}}MediaWikiClient implements Closeable {

	@Getter
	private final String botname;
	private final {{PREFIX}}ApiExecutor executor;

	/** Creates a client with its own default HTTP connection pool. */
	public {{PREFIX}}MediaWikiClient({{PREFIX}}Site site, String botname, String oauthToken) {
		this(botname, new {{PREFIX}}ApiExecutor(site, oauthToken));
	}

	/** Creates a client with a custom retry strategy. */
	public {{PREFIX}}MediaWikiClient({{PREFIX}}Site site, String botname, String oauthToken,
			{{PREFIX}}RetryStrategy retryStrategy) {
		this(botname, new {{PREFIX}}ApiExecutor(site, oauthToken, retryStrategy));
	}

	/** Creates a client with a custom page cache. */
	public {{PREFIX}}MediaWikiClient({{PREFIX}}Site site, String botname, String oauthToken,
			{{PREFIX}}PageCache pageCache) {
		this(botname, new {{PREFIX}}ApiExecutor(site, oauthToken, pageCache));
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
		this(botname, new {{PREFIX}}ApiExecutor(site, oauthToken, client, closeClient));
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
		this(botname, new {{PREFIX}}ApiExecutor(site, oauthToken, client, closeClient,
			retryStrategy, pageCache));
	}

	/** Wraps an already configured executor; {@link #close()} closes it too. */
	public {{PREFIX}}MediaWikiClient(String botname, {{PREFIX}}ApiExecutor executor) {
		this.botname = botname;
		this.executor = executor;
	}

	@Override
	public void close() throws IOException {
		executor.close();
	}

	/** a title-only page reference bound to this client's site and executor */
	public @Nullable {{PREFIX}}PageRef page(String title) {
		return executor.page(title);
	}

	/** an id-only page reference bound to this client's site and executor */
	public @Nullable {{PREFIX}}PageRef page(int id) {
		return executor.page(id);
	}

	/** a page reference with whichever of id/title are present */
	public @Nullable {{PREFIX}}PageRef page(@Nullable Integer id, @Nullable String title) {
		return executor.page(id, title);
	}

	public @Nullable {{PREFIX}}PageRef page(@Nullable {{PREFIX}}PageTitle title) {
		return executor.page(title);
	}

	public @Nullable {{PREFIX}}PageRef createPageRef(@Nullable Integer pageid, @Nullable String title) {
		return executor.createPageRef(pageid, title);
	}

	public @Nullable {{PREFIX}}PageRef createPageRef(@Nullable Integer pageid, @Nullable {{PREFIX}}PageTitle title) {
		return executor.createPageRef(pageid, title);
	}

	public @Nullable {{PREFIX}}PageRef createPageRef(@Nullable String title) {
		return executor.createPageRef(title);
	}

	public @Nullable {{PREFIX}}PageRef createPageRef(int pageid) {
		return executor.createPageRef(pageid);
	}

	public @Nullable {{PREFIX}}PageRef createPageRef(@Nullable {{PREFIX}}PageTitle title) {
		return executor.createPageRef(title);
	}

	public @Nullable {{PREFIX}}PageRef createPageRef({{PREFIX}}NS ns, @Nullable String name) {
		return executor.createPageRef(ns, name);
	}

	public @Nullable String getWikitext({{PREFIX}}ContainsPageRef page) throws {{PREFIX}}MissingPageException {
		var q = {{PREFIX}}Parse.create()
				.prop({{PREFIX}}ParseProp.WIKITEXT)
				.page(page);

		var response = executor.run(q, {{PREFIX}}ParseResponse.class);
		return response == null ? null : response.getWikitext();
	}

	public boolean exists({{PREFIX}}ContainsPageRef page) {
		var ref = page.toPageRef();
		if(ref == null) return false;
		if(ref.hasId()) return true;

		var q = {{PREFIX}}Query.create()
			.titles(page);

		var resp = executor.run(q, {{PREFIX}}QueryResponse.class);
		if(resp == null) return false;
		var pages = resp.getPages();
		if(pages == null || pages.isEmpty())
			return false;
		return !Boolean.TRUE.equals(pages.getFirst().getMissing());
	}

	public {{PREFIX}}Page getPageProperties({{PREFIX}}ContainsPageRef page, {{PREFIX}}QueryPropModule... props) {
		var q = {{PREFIX}}Query.create()
				.prop(props)
				.titles(page);

		var resp = executor.run(q, {{PREFIX}}QueryResponse.class);
		if(resp == null)
			throw new IllegalStateException("Query returned no pages");
		var pages = resp.getPages();
		if(pages == null || pages.isEmpty())
			throw new IllegalStateException("Query returned no pages");
		return pages.getFirst();
	}

	public @Nullable {{PREFIX}}EditResponse edit({{PREFIX}}ContainsPageRef page, String content, String reason) {
		return edit(page, content, reason, null);
	}

	public @Nullable {{PREFIX}}EditResponse edit({{PREFIX}}ContainsPageRef page, String content, String reason, @Nullable {{PREFIX}}EditContentmodel contentModel) {
		log.info("Editing {}", page);
		var q = {{PREFIX}}Edit.create(page)
				.text(content)
				.bot(true)
				.summary(botname+": "+reason);
		if(contentModel != null)
			q.contentmodel(contentModel);
		var response = executor.run(q, {{PREFIX}}EditResponse.class);
		if(response == null)
			throw new IllegalStateException("Edit returned no response");
		return response;
	}

	public <T extends {{PREFIX}}ApiResponse> @Nullable T run({{PREFIX}}MainActionModule action, Class<T> type) {
		return executor.run(action, type);
	}

	public <T extends {{PREFIX}}ApiResponse> @Nullable T run({{PREFIX}}MainActionModule action) {
		return executor.run(action);
	}

	public <T extends {{PREFIX}}ApiResponse> @Nullable T run({{PREFIX}}ResponseAction<T> action) {
		return executor.run(action);
	}

	public <T> RequestResult<T> complexRun({{PREFIX}}MainActionModule action, String mappedField, JavaType type) {
		return executor.complexRun(action, mappedField, type);
	}
}
