package {{PACKAGE}}.action;

import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;

import {{PACKAGE}}.{{PREFIX}}Site;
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
import {{PACKAGE}}.common.{{PREFIX}}NS;
import {{PACKAGE}}.common.{{PREFIX}}PageCache;
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import {{PACKAGE}}.common.{{PREFIX}}PageRefCreator;
import {{PACKAGE}}.common.{{PREFIX}}PageTitle;
import {{PACKAGE}}.common.{{PREFIX}}RetryStrategy;
import lombok.Getter;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JavaType;

@Slf4j
public class {{PREFIX}}ActionClient implements {{PREFIX}}PageRefCreator {

	@Getter
	private final String botname;
	private final {{PREFIX}}ActionExecutor executor;

	/** Creates an Action client with its own default HTTP connection pool. */
	public {{PREFIX}}ActionClient({{PREFIX}}Site site, String botname, String oauthToken) {
		this(botname, new {{PREFIX}}ActionExecutor(site, oauthToken));
	}

	public {{PREFIX}}ActionClient({{PREFIX}}Site site, String botname, String oauthToken,
			{{PREFIX}}RetryStrategy retryStrategy) {
		this(botname, new {{PREFIX}}ActionExecutor(site, oauthToken, retryStrategy));
	}

	public {{PREFIX}}ActionClient({{PREFIX}}Site site, String botname, String oauthToken,
			{{PREFIX}}PageCache pageCache) {
		this(botname, new {{PREFIX}}ActionExecutor(site, oauthToken, pageCache));
	}

	public {{PREFIX}}ActionClient({{PREFIX}}Site site, String botname, String oauthToken,
			CloseableHttpClient client) {
		this(site, botname, oauthToken, client, false);
	}

	public {{PREFIX}}ActionClient({{PREFIX}}Site site, String botname, String oauthToken,
			CloseableHttpClient client, boolean closeClient) {
		this(botname, new {{PREFIX}}ActionExecutor(site, oauthToken, client, closeClient));
	}

	public {{PREFIX}}ActionClient({{PREFIX}}Site site, String botname, String oauthToken,
			CloseableHttpClient client, boolean closeClient,
			{{PREFIX}}RetryStrategy retryStrategy, {{PREFIX}}PageCache pageCache) {
		this(botname, new {{PREFIX}}ActionExecutor(site, oauthToken, client, closeClient,
			retryStrategy, pageCache));
	}

	/** Wraps an already configured Action executor. */
	public {{PREFIX}}ActionClient(String botname, {{PREFIX}}ActionExecutor executor) {
		this.botname = botname;
		this.executor = executor;
	}

	/** a title-only page reference bound to this client's site and executor */
	public @Nullable {{PREFIX}}PageRef page(String title) {
		return executor.page(title);
	}

	public @Nullable {{PREFIX}}PageRef page(int id) {
		return executor.page(id);
	}

	public @Nullable {{PREFIX}}PageRef page(@Nullable Integer id, @Nullable String title) {
		return executor.page(id, title);
	}

	public @Nullable {{PREFIX}}PageRef page(@Nullable {{PREFIX}}PageTitle title) {
		return executor.page(title);
	}

	@Override
	public {{PREFIX}}PageRef createPageRef(int pageid, @NonNull String title) {
		return {{PREFIX}}PageRef.of(executor, pageid, title);
	}

	@Override
	public {{PREFIX}}PageRef createPageRef(int pageid, @NonNull {{PREFIX}}PageTitle title) {
		return {{PREFIX}}PageRef.of(executor, pageid, title);
	}

	@Override
	public {{PREFIX}}PageRef createPageRef(@NonNull String title) {
		return {{PREFIX}}PageRef.of(executor, title);
	}

	@Override
	public {{PREFIX}}PageRef createPageRef(int pageid) {
		return {{PREFIX}}PageRef.of(executor, pageid);
	}

	@Override
	public {{PREFIX}}PageRef createPageRef(@NonNull {{PREFIX}}PageTitle title) {
		return {{PREFIX}}PageRef.of(executor, title);
	}

	@Override
	public {{PREFIX}}PageRef createPageRef(@NonNull {{PREFIX}}NS ns, @NonNull String name) {
		return {{PREFIX}}PageRef.of(executor, ns, name);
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
