package {{PACKAGE}};

import {{PACKAGE}}.{{PREFIX}}Site;
import {{PACKAGE}}.{{PREFIX}}ApiExecutor.RequestResult;
import {{PACKAGE}}.modules.{{PREFIX}}Edit;
import {{PACKAGE}}.modules.{{PREFIX}}Parse;
import {{PACKAGE}}.modules.{{PREFIX}}Query;
import {{PACKAGE}}.parameters.{{PREFIX}}EditContentmodel;
import {{PACKAGE}}.parameters.{{PREFIX}}MainAction.{{PREFIX}}MainActionModule;
import {{PACKAGE}}.parameters.{{PREFIX}}ParseProp;
import {{PACKAGE}}.parameters.{{PREFIX}}QueryProp.{{PREFIX}}QueryPropModule;
import {{PACKAGE}}.common.{{PREFIX}}Exceptions.{{PREFIX}}MissingPageException;
import {{PACKAGE}}.common.{{PREFIX}}ContainsPageRef;
import {{PACKAGE}}.responses.{{PREFIX}}EditResponse;
import {{PACKAGE}}.responses.{{PREFIX}}IResponse;
import {{PACKAGE}}.responses.{{PREFIX}}ParseResponse;
import {{PACKAGE}}.responses.{{PREFIX}}QueryResponse;
import {{PACKAGE}}.responses.{{PREFIX}}QueryResponse.QRPage;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JavaType;

@Slf4j
public class {{PREFIX}}MediaWikiClient {

	@Getter
	private final String botname;
	private final {{PREFIX}}ApiExecutor executor;

	public {{PREFIX}}MediaWikiClient({{PREFIX}}Site site, String botname, String oauthToken) {
		this.executor = new {{PREFIX}}ApiExecutor(site, oauthToken);
		this.botname = botname;
	}

	public String getWikitext({{PREFIX}}ContainsPageRef page) throws {{PREFIX}}MissingPageException {
		var q = {{PREFIX}}Parse.create()
				.prop({{PREFIX}}ParseProp.WIKITEXT)
				.page(page);

		return executor.run(q, {{PREFIX}}ParseResponse.class).getWikitext();
	}

	public boolean exists({{PREFIX}}ContainsPageRef page) {
		if(page.toPageRef().hasId()) return true;

		var q = {{PREFIX}}Query.create()
			.titles(page);

		var resp = executor.run(q, {{PREFIX}}QueryResponse.class);
		if(resp.getPages().isEmpty()) return false;
		return !Boolean.TRUE.equals(resp.getPages().getFirst().getMissing());
	}

	public QRPage getPageProperties({{PREFIX}}ContainsPageRef page, {{PREFIX}}QueryPropModule... props) {
		var q = {{PREFIX}}Query.create()
				.prop(props)
				.titles(page);

		var resp = executor.run(q, {{PREFIX}}QueryResponse.class);
		return resp.getPages().getFirst();
	}

	public {{PREFIX}}EditResponse edit({{PREFIX}}ContainsPageRef page, String content, String reason) {
		return edit(page, content, reason, null);
	}

	public {{PREFIX}}EditResponse edit({{PREFIX}}ContainsPageRef page, String content, String reason, {{PREFIX}}EditContentmodel contentModel) {
		log.info("Editing {}", page);
		var q = {{PREFIX}}Edit.create(page)
				.text(content)
				.bot(true)
				.contentmodel(contentModel)
				.summary(botname+": "+reason);
		return executor.run(q, {{PREFIX}}EditResponse.class);
	}

	public <T extends {{PREFIX}}IResponse<T>> T run({{PREFIX}}MainActionModule action, Class<T> type) {
		return executor.run(action, type);
	}

	public <T> RequestResult<T> complexRun({{PREFIX}}MainActionModule action, String mappedField, JavaType type) {
		return executor.complexRun(action, mappedField, type);
	}
}
