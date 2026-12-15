package online.hegner.mwapigen.apigen.rest;

import lombok.Getter;

@Getter
public class RestField {

	private final String rawName;
	private final String javaName;
	private final String javaType;
	private final boolean required;
	private final String description;

	public RestField(String rawName, String javaName, String javaType,
			boolean required, String description) {
		this.rawName = rawName;
		this.javaName = javaName;
		this.javaType = javaType;
		this.required = required;
		this.description = description;
	}

	public String getNullableJavaType() {
		return RestNaming.nullableType(javaType);
	}

	public boolean isJsonPropertyRequired() {
		return !rawName.equals(javaName);
	}
}
