package {{PACKAGE}}.action.responses;

import {{PACKAGE}}.common.ApiResponse;
import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import {{PACKAGE}}.common.AnyJson;
import {{PACKAGE}}.common.pageref.PageTitle;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Response of <a href="https://www.mediawiki.org/wiki/API:Delete">action=delete</a>.
 * See <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiDelete.php">includes/Api/ApiDelete.php</a>.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class DeleteResponse extends AnyJson implements ApiResponse {

	@Getter(AccessLevel.NONE)
	@Setter(AccessLevel.NONE)
	@JsonProperty("title")
	private PageTitle page;
	private @Nullable String reason;
	private @Nullable Long logid;
	/** true when the deletion was scheduled instead of performed */
	private @Nullable Boolean scheduled;

	/**
	 * Returns the referenced page.
	 */
	@JsonIgnore
	public PageTitle getPage() {
		return page;
	}

	/**
	 * Sets the referenced page.
	 */
	public void setPage(PageTitle page) {
		this.page = page;
	}

}
