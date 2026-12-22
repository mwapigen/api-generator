package {{PACKAGE}}.action.responses;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import {{PACKAGE}}.common.AnyJson;
import {{PACKAGE}}.common.pageref.PageId;
import {{PACKAGE}}.common.pageref.PageRef;
import {{PACKAGE}}.common.pageref.PageTitle;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * One entry of {@code list=logevents}; see
 * <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQueryLogEvents.php">includes/Api/ApiQueryLogEvents.php</a>.
 * The page reference may carry only an id, only a title, or both.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class LogEvent extends AnyJson {

	/** integer, not NS: log entries may refer to outdated namespaces */
	private @Nullable Integer ns;
	private @Nullable Long logid;
	@JsonUnwrapped
	private @Nullable PageRef page;
	private @Nullable PageId logpage;
	private @Nullable Long revid;
	private @Nullable LogParams params;
	private @Nullable String type;
	private @Nullable String action;
	private @Nullable String user;
	private @Nullable Long userid;
	private @Nullable Instant timestamp;
	private @Nullable String comment;
	private @Nullable Boolean anon;
	private @Nullable Boolean deleted;
	private @Nullable Boolean suppressed;
	private @Nullable Boolean actionhidden;
	private @Nullable Boolean userhidden;
	private @Nullable Boolean commenthidden;
	private @Nullable List<String> tags;

	/**
	 * Log-type-specific parameters as formatted for the API by MediaWiki's
	 * {@code LogFormatter::formatParametersForApi()}. Common fields are typed;
	 * unknown keys remain available through {@link AnyJson#get(String)}.
	 */
	@Getter
	@Setter
	@EqualsAndHashCode(callSuper = true)
	@ToString(callSuper = true)
	public static class LogParams extends AnyJson {

		/** user id, e.g. for newusers/create */
		private @Nullable Long userid;

		/** move target namespace */
		@JsonProperty("target_ns")
		private @Nullable Integer targetNs;

		/** move target title */
		@JsonProperty("target_title")
		private @Nullable PageTitle targetTitle;

		/** whether a move left no redirect */
		private @Nullable Boolean suppressredirect;

		/** legacy alias used by older move log entries */
		private @Nullable Boolean suppressedredirect;

		/** block duration, e.g. {@code "3 days"} or {@code "infinity"} */
		private @Nullable String duration;

		/** localized block duration string */
		@JsonProperty("duration-l10n")
		private @Nullable String durationL10n;

		/** block expiry, when not indefinite */
		private @Nullable Instant expiry;

		/** block flags, e.g. {@code anononly}, {@code nocreate} */
		private @Nullable List<String> flags;

		/** whether a block is sitewide (as opposed to partial) */
		private @Nullable Boolean sitewide;

		/** number of targets affected by a block */
		private @Nullable Long finalTargetCount;

		/** partial block restrictions */
		private @Nullable Restrictions restrictions;

		/** user groups before a rights change */
		private @Nullable List<String> oldgroups;

		/** user groups after a rights change */
		private @Nullable List<String> newgroups;

		/** metadata for groups before a rights change */
		private @Nullable List<GroupMetadata> oldmetadata;

		/** metadata for groups after a rights change */
		private @Nullable List<GroupMetadata> newmetadata;

		/** patrol log current revision id */
		private @Nullable Long cur;

		/** patrol log previous revision id */
		private @Nullable Long prev;

		/** whether a patrol was automatic */
		private @Nullable Boolean auto;

		/** deleted revision/log ids */
		private @Nullable List<Long> ids;

		/** delete log entry type */
		private @Nullable String type;

		/** partial block restrictions */
		@Getter
		@Setter
		@EqualsAndHashCode(callSuper = true)
		@ToString(callSuper = true)
		public static class Restrictions extends AnyJson {
			private @Nullable List<RestrictionPage> pages;
			private @Nullable List<Integer> namespaces;
			private @Nullable List<String> actions;
		}

		/** one page entry in partial block restrictions */
		@Getter
		@Setter
		@EqualsAndHashCode(callSuper = true)
		@ToString(callSuper = true)
		public static class RestrictionPage extends AnyJson {
			@JsonProperty("page_ns")
			private @Nullable Integer pageNs;
			@JsonProperty("page_title")
			private @Nullable PageTitle pageTitle;
		}

		/** expiry metadata for one changed user group */
		@Getter
		@Setter
		@EqualsAndHashCode(callSuper = true)
		@ToString(callSuper = true)
		public static class GroupMetadata extends AnyJson {
			private @Nullable String group;
			private @Nullable String expiry;
		}
	}
}
