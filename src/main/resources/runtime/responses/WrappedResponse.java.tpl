package {{PACKAGE}}.responses;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;
import tools.jackson.databind.JsonNode;

@Data
public class {{PREFIX}}WrappedResponse {

	private Boolean batchcomplete;
	@JsonProperty("query-continue-offset")
	private Integer queryContinueOffset;
	private List<{{PREFIX}}ApiWarning> warnings;
	private List<{{PREFIX}}ApiError> errors;
	@JsonProperty("continue")
	private Map<String, String> continueMap;
	private Map<String, JsonNode> otherFields = new LinkedHashMap<>();

	@JsonAnySetter
	public void setAnyJson(String prop, JsonNode val) {
		otherFields.put(prop, val);
	}

	@Data
	public static class {{PREFIX}}ApiWarning {
		private String code;
		private String text;
		private String module;
	}

	@Data
	public static class {{PREFIX}}ApiError {
		private String code;
		private String module;
		private String text;
	}
}
