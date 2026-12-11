package {{PACKAGE}};

import {{PACKAGE}}.Wiki;
import {{PACKAGE}}.{{PREFIX}}.RequestResult;
import {{PACKAGE}}.api.generated.{{PREFIX}}Edit;
import {{PACKAGE}}.api.generated.{{PREFIX}}Parse;
import {{PACKAGE}}.api.generated.{{PREFIX}}Query;
import {{PACKAGE}}.api.generated.params.{{PREFIX}}EditContentmodel;
import {{PACKAGE}}.api.generated.params.{{PREFIX}}MainAction.{{PREFIX}}MainActionModule;
import {{PACKAGE}}.api.generated.params.{{PREFIX}}ParseProp;
import {{PACKAGE}}.api.generated.params.{{PREFIX}}QueryProp.{{PREFIX}}QueryPropModule;
import {{PACKAGE}}.api.model.AAPIExceptions.AAPIMissingPageException;
import {{PACKAGE}}.api.model.ContainsPageRef;
import {{PACKAGE}}.api.responses.EditResponse;
import {{PACKAGE}}.api.responses.IResponse;
import {{PACKAGE}}.api.responses.ParseResponse;
import {{PACKAGE}}.api.responses.QueryResponse;
import {{PACKAGE}}.api.responses.QueryResponse.QRPage;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JavaType;

@Slf4j
public class MWApi {

	@Getter
	private final String botname;
	private final {{PREFIX}} api;

	public MWApi(Wiki wiki, String botname, String oauthToken, String oauthSecret) {
		this.api = new {{PREFIX}}(wiki, oauthToken, oauthSecret);
		this.botname = botname;
	}

	public String getWikitext(ContainsPageRef page) throws AAPIMissingPageException {
		var q = {{PREFIX}}Parse.create()
				.prop({{PREFIX}}ParseProp.WIKITEXT)
				.page(page);

		return api.run(q, ParseResponse.class).getWikitext();
	}

	public boolean exists(ContainsPageRef page) {
		if(page.toPageRef().hasId()) return true;

		var q = {{PREFIX}}Query.create()
			.titles(page);

		var resp = api.run(q, QueryResponse.class);
		if(resp.getPages().isEmpty()) return false;
		return !Boolean.TRUE.equals(resp.getPages().getFirst().getMissing());
	}

	public QRPage getPageProperties(ContainsPageRef page, {{PREFIX}}QueryPropModule... props) {
		var q = {{PREFIX}}Query.create()
				.prop(props)
				.titles(page);

		var resp = api.run(q, QueryResponse.class);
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
		return api.run(q, EditResponse.class);
	}

	public <T extends IResponse<T>> T run({{PREFIX}}MainActionModule action, Class<T> type) {
		return api.run(action, type);
	}

	public <T> RequestResult<T> complexRun({{PREFIX}}MainActionModule action, String mappedField, JavaType type) {
		return api.complexRun(action, mappedField, type);
	}
}
