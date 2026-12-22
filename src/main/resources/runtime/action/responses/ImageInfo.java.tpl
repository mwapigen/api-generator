package {{PACKAGE}}.action.responses;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

import {{PACKAGE}}.common.AnyJson;
import {{PACKAGE}}.common.pageref.PageTitle;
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
public class ImageInfo extends AnyJson {

	private @Nullable Instant timestamp;
	private @Nullable PageTitle canonicaltitle;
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
	private @Nullable List<Metadata> metadata;
	private @Nullable List<Metadata> commonmetadata;
	/** associative map keyed by extended-metadata name */
	private @Nullable ExtMetadata extmetadata;
	private @Nullable Map<Integer, ThumbUrl> thumburls;

	/**
	 * One metadata entry returned by {@code prop=imageinfo}.
	 */
	@Getter
	@Setter
	@EqualsAndHashCode(callSuper = true)
	@ToString(callSuper = true)
	public static class Metadata extends AnyJson {
		private @Nullable String name;
		private @Nullable JsonNode value;
	}

	/**
	 * Extended metadata returned by {@code iiprop=extmetadata}. Common keys
	 * are typed; unknown keys remain available through
	 * {@link AnyJson#get(String)}.
	 */
	@Getter
	@Setter
	@EqualsAndHashCode(callSuper = true)
	@ToString(callSuper = true)
	public static class ExtMetadata extends AnyJson {
		@JsonProperty("ImageDescription")
		private @Nullable ExtMetadataValue imageDescription;
		@JsonProperty("Artist")
		private @Nullable ExtMetadataValue artist;
		@JsonProperty("Credit")
		private @Nullable ExtMetadataValue credit;
		@JsonProperty("LicenseShortName")
		private @Nullable ExtMetadataValue licenseShortName;
		@JsonProperty("LicenseUrl")
		private @Nullable ExtMetadataValue licenseUrl;
		@JsonProperty("UsageTerms")
		private @Nullable ExtMetadataValue usageTerms;
		@JsonProperty("Copyrighted")
		private @Nullable ExtMetadataValue copyrighted;
		@JsonProperty("AttributionRequired")
		private @Nullable ExtMetadataValue attributionRequired;
		@JsonProperty("DateTimeOriginal")
		private @Nullable ExtMetadataValue dateTimeOriginal;
		@JsonProperty("Categories")
		private @Nullable ExtMetadataValue categories;
		@JsonProperty("ObjectName")
		private @Nullable ExtMetadataValue objectName;
		@JsonProperty("Restrictions")
		private @Nullable ExtMetadataValue restrictions;
	}

	/** One extended metadata value and its source. */
	@Getter
	@Setter
	@EqualsAndHashCode(callSuper = true)
	@ToString(callSuper = true)
	public static class ExtMetadataValue extends AnyJson {
		private @Nullable JsonNode value;
		private @Nullable String source;
		private @Nullable String hidden;
	}

	/** One thumbnail URL entry in {@code imageinfo.thumburls}. */
	@Getter
	@Setter
	@EqualsAndHashCode(callSuper = true)
	@ToString(callSuper = true)
	public static class ThumbUrl extends AnyJson {
		private @Nullable String url;
		private @Nullable Integer width;
		private @Nullable Integer height;
	}
}
