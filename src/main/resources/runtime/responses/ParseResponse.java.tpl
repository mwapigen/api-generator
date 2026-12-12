package {{PACKAGE}}.responses;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import {{PACKAGE}}.common.{{PREFIX}}NS;
import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import {{PACKAGE}}.common.{{PREFIX}}ContainsPageRef;
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import {{PACKAGE}}.common.{{PREFIX}}PageTitle;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class {{PREFIX}}ParseResponse extends {{PREFIX}}AnyJson implements {{PREFIX}}IResponse<{{PREFIX}}ParseResponse>, {{PREFIX}}ContainsPageRef {
	@JsonUnwrapped
	private {{PREFIX}}PageRef page;
	private String wikitext;
	private String text;
	private Properties properties;
	private List<Category> categories;
	private List<Link> links;

	@Override
	public {{PREFIX}}PageRef toPageRef() {
		return page;
	}

	@Data
	public static class Link {
		private {{PREFIX}}NS ns;
		private {{PREFIX}}PageTitle title;
		private boolean exists;
	}

	@Data
	public static class Category {
		private String sortkey;
		private String category;
	}

	@Data
	public static class Properties {
		@JsonProperty("page_image_free")
		private String pageImageFree;
	}
}
