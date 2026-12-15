package {{PACKAGE}}.action.responses;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import tools.jackson.databind.JsonNode;

/**
 * Image/file metadata, from {@code prop=imageinfo}, {@code prop=stashimageinfo}
 * and the {@code imageinfo} returned by {@code action=upload}. See
 * <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQueryImageInfo.php">includes/Api/ApiQueryImageInfo.php</a>.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}ImageInfo extends {{PREFIX}}AnyJson {

	private @Nullable Instant timestamp;
	private @Nullable String canonicaltitle;
	private @Nullable String user;
	private @Nullable Long userid;
	private @Nullable String comment;
	private @Nullable String url;
	private @Nullable String descriptionurl;
	private @Nullable String descriptionshorturl;
	private @Nullable Long size;
	private @Nullable Integer width;
	private @Nullable Integer height;
	private @Nullable Integer bitdepth;
	private @Nullable String sha1;
	private @Nullable String mime;
	private @Nullable String mediatype;
	private @Nullable String archivename;
	private @Nullable Boolean badfile;
	private @Nullable Boolean filemissing;
	/** list of {{@code name}/{@code value}} entries; values may themselves be lists */
	private @Nullable List<{{PREFIX}}Metadata> metadata;
	private @Nullable List<{{PREFIX}}Metadata> commonmetadata;
	/** associative map keyed by extended-metadata name */
	private @Nullable Map<String, JsonNode> extmetadata;
	private @Nullable Map<String, JsonNode> thumburls;

	@Getter
	@Setter
	@EqualsAndHashCode(callSuper = true)
	@ToString(callSuper = true)
	public static class {{PREFIX}}Metadata extends {{PREFIX}}AnyJson {
		private @Nullable String name;
		private @Nullable JsonNode value;
	}
}
