package {{PACKAGE}}.action.responses;

import {{PACKAGE}}.common.{{PREFIX}}ApiResponse;
import org.jspecify.annotations.Nullable;

import java.util.Map;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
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
public class {{PREFIX}}UploadResponse extends {{PREFIX}}AnyJson implements {{PREFIX}}ApiResponse {

	public enum {{PREFIX}}Result {
		Success,
		Warning,
		Poll,
		Continue,
		Failure
	}

	private @Nullable {{PREFIX}}Result result;
	private @Nullable String filename;
	private @Nullable String filekey;
	/** backward-compatible alias of {@link #filekey} */
	private @Nullable String sessionkey;
	/** async/chunked upload stage, e.g. {@code uploading}, {@code assembling}, {@code queued} */
	private @Nullable String stage;
	private @Nullable Long offset;
	private @Nullable Map<String, JsonNode> warnings;
	private @Nullable {{PREFIX}}ImageInfo imageinfo;
}
