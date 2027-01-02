package {{PACKAGE}}.action;

import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;

import {{PACKAGE}}.Site;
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
import {{PACKAGE}}.common.RetryStrategy;
import {{PACKAGE}}.common.pageref.MWTitle;
import {{PACKAGE}}.common.pageref.PageCache;
import {{PACKAGE}}.common.pageref.PageId;
import {{PACKAGE}}.common.pageref.PageRef;
import {{PACKAGE}}.common.pageref.MWRef;
import {{PACKAGE}}.common.pageref.PageTitle;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JavaType;

/**
 * High-level facade for the Action API using a shared executor.
 */
@Slf4j
public class ActionClient {

	@Getter
	private final @Nullable String botname;
	private final ActionExecutor executor;

	/** Creates an Action client with its own default HTTP connection pool. */
	public ActionClient(Site site, String botname, String oauthToken) {
		this(botname, new ActionExecutor(site, oauthToken));
	}

	/**
	 * Creates an Action client.
	 */
	public ActionClient(Site site, String botname, String oauthToken,
			RetryStrategy retryStrategy) {
		this(botname, new ActionExecutor(site, oauthToken, retryStrategy));
	}

	/**
	 * Creates an Action client.
	 */
	public ActionClient(Site site, String botname, String oauthToken,
			PageCache pageCache) {
		this(botname, new ActionExecutor(site, oauthToken, pageCache));
	}

	/**
	 * Creates an Action client.
	 */
	public ActionClient(Site site, String botname, String oauthToken,
			CloseableHttpClient client) {
		this(site, botname, oauthToken, client, false);
	}

	/**
	 * Creates an Action client.
	 */
	public ActionClient(Site site, String botname, String oauthToken,
			CloseableHttpClient client, boolean closeClient) {
		this(botname, new ActionExecutor(site, oauthToken, client, closeClient));
	}

	/**
	 * Creates an Action client.
	 */
	public ActionClient(Site site, String botname, String oauthToken,
			CloseableHttpClient client, boolean closeClient,
			RetryStrategy retryStrategy, PageCache pageCache) {
		this(botname, new ActionExecutor(site, oauthToken, client, closeClient,
			retryStrategy, pageCache));
	}

	/** Wraps an already configured Action executor without a bot-name prefix. */
	public ActionClient(ActionExecutor executor) {
		this.botname = null;
		this.executor = executor;
	}

	/** Wraps an already configured Action executor with a bot-name summary prefix. */
	public ActionClient(String botname, ActionExecutor executor) {
		this.botname = botname;
		this.executor = executor;
	}

	/** a title-only page reference */
	public @Nullable PageTitle page(String title) {
		return executor.page(title);
	}

	/** an id-only page reference bound to this client's site */
	public @Nullable PageId page(int id) {
		return executor.page(id);
	}

	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageRef page(@Nullable Integer id, @Nullable String title) {
		return executor.page(id, title);
	}

	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageTitle page(@Nullable PageTitle title) {
		return executor.page(title);
	}

	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageTitle page(@Nullable MWTitle title) {
		return executor.page(title);
	}

	/**
	 * Creates or normalizes a page reference for this site.
	 */
	public @Nullable PageId page(@Nullable PageId id) {
		return executor.page(id);
	}

	/**
	 * Fetches the raw wikitext of a page.
	 */
	public @Nullable String getWikitext(MWRef page) throws ApiException {
		var q = Parse.create()
				.prop(ParseProp.WIKITEXT)
				.page(page);

		var response = executor.run(q);
		return response == null ? null : response.getWikitext();
	}

	/**
	 * Checks whether a page exists.
	 */
	public boolean exists(MWRef page) throws ApiException {
		if(page instanceof PageId) return true;

		var q = Query.create()
			.titles(page);

		var resp = executor.run(q);
		if(resp == null) return false;
		var pages = resp.getPages();
		if(pages == null || pages.isEmpty())
			return false;
		return !Boolean.TRUE.equals(pages.getFirst().getMissing());
	}

	/**
	 * Queries page properties for a page.
	 */
	public Page getPageProperties(MWRef page, QueryPropModule... props) throws ApiException {
		var q = Query.create()
				.prop(props)
				.titles(page);

		var resp = executor.run(q);
		if(resp == null)
			throw new IllegalStateException("Query returned no pages");
		var pages = resp.getPages();
		if(pages == null || pages.isEmpty())
			throw new IllegalStateException("Query returned no pages");
		return pages.getFirst();
	}

	/**
	 * Edits a page and returns the edit response.
	 */
	public @Nullable EditResponse edit(MWRef page, String content, String reason) throws ApiException {
		return edit(page, content, reason, null);
	}

	/**
	 * Edits a page and returns the edit response.
	 */
	public @Nullable EditResponse edit(MWRef page, String content, String reason, @Nullable EditContentmodel contentModel) throws ApiException {
		log.info("Editing {}", page);
		var summary = botname == null || botname.isBlank() ? reason : botname+": "+reason;
		var q = Edit.create(page)
				.text(content)
				.bot(true)
				.summary(summary);
		if(contentModel != null)
			q.contentmodel(contentModel);
		var response = executor.run(q);
		if(response == null)
			throw new IllegalStateException("Edit returned no response");
		return response;
	}

	/**
	 * Runs an Action API module and returns its typed response.
	 */
	public <T extends ApiResponse> @Nullable T run(Module<?> action, Class<T> type) throws ApiException {
		return executor.run(action, type);
	}

	/**
	 * Runs an Action API module and returns its typed response.
	 */
	public <RESPONSE extends ApiResponse> @Nullable RESPONSE run(Module<RESPONSE> action) throws ApiException {
		return executor.run(action);
	}

	/**
	 * Runs a module and returns both the response envelope and a mapped result.
	 */
	public <T> RequestResult<T> complexRun(Module<?> action, String mappedField, JavaType type) throws ApiException {
		return executor.complexRun(action, mappedField, type);
	}
}
