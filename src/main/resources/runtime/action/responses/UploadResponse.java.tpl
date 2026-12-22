package {{PACKAGE}}.action.responses;

import {{PACKAGE}}.common.ApiResponse;
import org.jspecify.annotations.Nullable;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import {{PACKAGE}}.common.AnyJson;
import {{PACKAGE}}.common.pageref.PageTitle;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import tools.jackson.databind.JsonNode;

/**
 * Response of <a href="https://www.mediawiki.org/wiki/API:Upload">action=upload</a>.
 * See <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiUpload.php">includes/Api/ApiUpload.php</a>.
 * {@code result} is used for normal, stashed, chunked and async uploads;
 * {@code warnings} is keyed by warning type (e.g. {@code exists},
 * {@code duplicate}) with type-specific values.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class UploadResponse extends AnyJson implements ApiResponse {

	/**
	 * Possible outcomes of an upload request.
	 */
	public enum Result {
		Success,
		Warning,
		Poll,
		Continue,
		Failure
	}

	private Result result;
	private @Nullable PageTitle filename;
	private @Nullable String filekey;
	/** backward-compatible alias of {@link #filekey} */
	private @Nullable String sessionkey;
	/** async/chunked upload stage, e.g. {@code uploading}, {@code assembling}, {@code queued} */
	private @Nullable String stage;
	private @Nullable Long offset;
	private @Nullable UploadWarnings warnings;
	private @Nullable ImageInfo imageinfo;

	/** Typical upload warning fields; unknown warning keys remain in AnyJson. */
	@Getter
	@Setter
	@EqualsAndHashCode(callSuper = true)
	@ToString(callSuper = true)
	public static class UploadWarnings extends AnyJson {
		private @Nullable PageTitle exists;
		private @Nullable List<PageTitle> duplicate;
		@JsonProperty("duplicate-archive")
		private @Nullable PageTitle duplicateArchive;
		private @Nullable PageTitle fileexists;
		private @Nullable PageTitle filemissing;
		private @Nullable PageTitle badfilename;
		private @Nullable PageTitle emptyfile;
		private @Nullable PageTitle filewasdeleted;
		@JsonProperty("no-change")
		private @Nullable PageTitle noChange;
		@JsonProperty("verification-error")
		private @Nullable JsonNode verificationError;
	}
}
