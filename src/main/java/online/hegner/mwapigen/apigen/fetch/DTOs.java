package online.hegner.mwapigen.apigen.fetch;

import java.util.List;
import java.util.Map;
import java.util.SequencedMap;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonValue;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Ported from bots-parent {@code io.github.pfwikis.bots.common.api.generator.api}
 * (paraminfo/siteinfo DTOs). All classes are nested here so that the generated
 * code and tests can reference them as {@code DTOs.GenAPI...}.
 */
public final class DTOs {

	private DTOs() {
	}

	@Data
	public static class GenAPIResult {
		private GenAPIParamInfo paraminfo;
		private boolean batchcomplete;
		private GenAPIQuery query;
	}

	@Data
	public static class GenAPIParamInfo {
		private String helpformat;
		private List<GenAPIModule> modules;

		@Data
		public static class GenAPIExample {
			private String query;
			private String description;
		}

		@Getter
		@Setter
		@ToString(callSuper = true)
		@EqualsAndHashCode(callSuper = true)
		public static class GenAPITemplateParameter extends GenAPIParameter {
			private JsonNode templatevars;
		}
	}

	@Data
	public static class GenAPIModule {
		private String name;
		private String classname;
		private String group;
		private String path;
		private String prefix;
		private String source;
		private String sourcename;
		private String licensetag;
		private String licenselink;
		private String description;
		private List<String> helpurls;
		private List<GenAPIParamInfo.GenAPIExample> examples;
		private List<GenAPIParameter> parameters;
		private List<GenAPIParamInfo.GenAPITemplateParameter> templatedparameters;
		private boolean readrights;
		private boolean writerights;
		private boolean mustbeposted;
		private String dynamicparameters;
		private boolean deprecated;
		private boolean internal;
		private boolean generator;
	}

	@Data
	public static class GenAPIParameter {
		private GenAPIModule module;
		private int index;
		private String name;
		private String description;
		private GenAPIParameterType type;
		private boolean required;
		@JsonProperty("default")
		private JsonNode defaultValue;
		private boolean deprecated;
		private boolean multi;
		// limits are Long: real paraminfo reports values beyond int range
		// (e.g. max=5368709120 on upload-related modules)
		private Long lowlimit;
		private Long highlimit;
		private Long limit;
		private Long min;
		private Long max;
		private Long highmax;
		private SequencedMap<String, String> submodules;
		private List<String> internalvalues;
		private List<String> deprecatedvalues;
		private List<String> enumValues;
		private List<String> subtypes;
		private boolean mustExist;
		private boolean sensitive;
		private String allspecifier;
		private GenAPITokenType tokentype;
		private Integer maxchars;
		private Integer maxbytes;
		private String submoduleparamprefix;
		private boolean allowsduplicates;
		private List<JsonNode> info;
		private int[] extranamespaces;

		public void setType(JsonNode type) throws JacksonException, IllegalArgumentException {
			if (type.isArray() && !type.isEmpty()) {
				this.type = GenAPIParameterType.ENUM;
				this.enumValues = List.of(Fetcher.JSON.treeToValue(type, String[].class));
			} else if (type.isArray() && type.isEmpty()) {
				this.type = GenAPIParameterType.STRING;
			} else {
				this.type = Fetcher.JSON.treeToValue(type, GenAPIParameterType.class);
			}
		}

		@RequiredArgsConstructor
		public enum GenAPIParameterType {
			ENUM("ENUM", null) {
				@Override
				public String codeToGetJsonValue(String name) {
					return name + ".getJsonValue()";
				}
			},
			INTEGER("integer", "Long") {
				@Override
				public String codeToGetJsonValue(String name) {
					return name + ".toString()";
				}
			},
			STRING("string", "String"),
			TEXT("text", "String"),
			USERT("user", "String"),
			BOOLEAN("boolean", "Boolean") {
				@Override
				public String codeToGetJsonValue(String name) {
					return name + ".toString()";
				}
			},
			TITLE("title", "String"),
			NAMESPACE("namespace", "NS") {
				@Override
				public String codeToGetJsonValue(String name) {
					return "Integer.toString(" + name + ".getId())";
				}
			},
			TIMESTAMP("timestamp", "Instant") {
				@Override
				public String codeToGetJsonValue(String name) {
					return name + ".truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()";
				}
			},
			UPLOAD("upload", "byte[]") {
				@Override
				public String codeToGetJsonValue(String name) {
					return name + ".toString()";
				}
			},
			PASSWORD("password", "String"),
			LIMIT("limit", "Integer") {
				@Override
				public String codeToGetJsonValue(String name) {
					return name + ".toString()";
				}
			},
			RAW("raw", "String"),
			EXPIRY("expiry", "Instant") {
				@Override
				public String codeToGetJsonValue(String name) {
					return name + ".truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()";
				}
			},
			GROUP("user-group", "UserGroup") {
				@Override
				public String codeToGetJsonValue(String name) {
					return name + ".getName()";
				}
			};

			@Getter(onMethod_ = @JsonValue)
			private final String jsonValue;
			@Getter
			private final String javaType;

			public String codeToGetJsonValue(String name) {
				return name;
			}
		}

		@RequiredArgsConstructor
		public enum GenAPITokenType {
			CSRF("csrf"),
			LOGIN("login"),
			CREATEACCOUNT("createaccount"),
			PATROL("patrol"),
			ROLLBACK("rollback"),
			USERRIGHTS("userrights"),
			WATCH("watch"),
			DELETEGLOBALACCOUNT("deleteglobalaccount"),
			SETGLOBALACCOUNTSTATUS("setglobalaccountstatus");

			@Getter(onMethod_ = @JsonValue)
			private final String jsonValue;
		}
	}

	@Data
	public static class GenAPIQuery {
		private GenAPIGeneral general;
		private List<GenAPIExtension> extensions;
		private Map<Integer, GenAPINamespace> namespaces;
		private List<GenAPIInterwiki> interwikimap;
		private List<UserGroup> usergroups;
		private List<GenAPIMessage> allmessages;

		@Data
		public static class GenAPIGeneral {
			private String generator;
		}

		@Data
		public static class GenAPIExtension {
			private String type;
			private String name;
			private String version;
			@JsonProperty("vcs-version")
			private String vcsVersion;
			private String url;
		}

		@Getter
		@Setter
		public static class UserGroup {
			private String name;
		}

		/** one i18n message from meta=allmessages; missing messages carry {@code missing} */
		@Data
		public static class GenAPIMessage {
			private String name;
			private String content;
			private Boolean missing;
		}
	}

	@Data
	public static class GenAPINamespace {
		private int id;
		@JsonProperty("case")
		private String firstLetterCase;
		private String name;
		private boolean subpages;
		private String canonical;
		private boolean content;
		private boolean nonincludable;
		private String namespaceprotection;
		private String defaultcontentmodel;
	}

	@Data
	public static class GenAPIInterwiki {
		private String prefix;
		private boolean local;
		private boolean trans;
		private String url;
		private boolean protorel;
	}
}
