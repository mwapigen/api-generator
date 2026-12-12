package {{PACKAGE}};

import {{PACKAGE}}.Site;
import {{PACKAGE}}.ApiExecutor.RequestResult;
import {{PACKAGE}}.endpoints.{{PREFIX}}Edit;
import {{PACKAGE}}.endpoints.{{PREFIX}}Parse;
import {{PACKAGE}}.endpoints.{{PREFIX}}Query;
import {{PACKAGE}}.parameters.{{PREFIX}}EditContentmodel;
import {{PACKAGE}}.parameters.{{PREFIX}}MainAction.{{PREFIX}}MainActionModule;
import {{PACKAGE}}.parameters.{{PREFIX}}ParseProp;
import {{PACKAGE}}.parameters.{{PREFIX}}QueryProp.{{PREFIX}}QueryPropModule;
import {{PACKAGE}}.common.AAPIExceptions.AAPIMissingPageException;
import {{PACKAGE}}.common.ContainsPageRef;
import {{PACKAGE}}.responses.EditResponse;
import {{PACKAGE}}.responses.IResponse;
import {{PACKAGE}}.responses.ParseResponse;
import {{PACKAGE}}.responses.QueryResponse;
import {{PACKAGE}}.responses.QueryResponse.QRPage;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JavaType;

@Slf4j
public class MediaWikiClient {

	@Getter
	private final String botname;
	private final ApiExecutor executor;

	public MediaWikiClient(Site site, String botname, String oauthToken) {
		this.executor = new ApiExecutor(site, oauthToken);
		this.botname = botname;
	}

	public String getWikitext(ContainsPageRef page) throws AAPIMissingPageException {
		var q = {{PREFIX}}Parse.create()
				.prop({{PREFIX}}ParseProp.WIKITEXT)
				.page(page);

		return executor.run(q, ParseResponse.class).getWikitext();
	}

	public boolean exists(ContainsPageRef page) {
		if(page.toPageRef().hasId()) return true;

		var q = {{PREFIX}}Query.create()
			.titles(page);

		var resp = executor.run(q, QueryResponse.class);
		if(resp.getPages().isEmpty()) return false;
		return !Boolean.TRUE.equals(resp.getPages().getFirst().getMissing());
	}

	public QRPage getPageProperties(ContainsPageRef page, {{PREFIX}}QueryPropModule... props) {
		var q = {{PREFIX}}Query.create()
				.prop(props)
				.titles(page);

		var resp = executor.run(q, QueryResponse.class);
		return resp.getPages().getFirst();
	}

	public EditResponse edit(ContainsPageRef page, String content, String reason) {
		return edit(page, content, reason, null);
	}

	public EditResponse edit(ContainsPageRef page, String content, String reason, {{PREFIX}}EditContentmodel contentModel) {
		log.info("Editing {}", page);
		var q = {{PREFIX}}Edit.create(page)
				.text(content)
				.bot(true)
				.contentmodel(contentModel)
				.summary(botname+": "+reason);
		return executor.run(q, EditResponse.class);
	}

	public <T extends IResponse<T>> T run({{PREFIX}}MainActionModule action, Class<T> type) {
		return executor.run(action, type);
	}

	public <T> RequestResult<T> complexRun({{PREFIX}}MainActionModule action, String mappedField, JavaType type) {
		return executor.complexRun(action, mappedField, type);
	}
}
