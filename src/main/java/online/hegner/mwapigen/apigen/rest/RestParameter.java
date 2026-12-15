package online.hegner.mwapigen.apigen.rest;

import lombok.Getter;

@Getter
public class RestParameter {

	private final String rawName;
	private final String javaName;
	private final String javaType;
	private final boolean required;
	private final boolean binary;
	private final boolean title;
	private final String description;

	public RestParameter(String rawName, String javaName, String javaType,
			boolean required, boolean binary, boolean title, String description) {
		this.rawName = rawName;
		this.javaName = javaName;
		this.javaType = javaType;
		this.required = required;
		this.binary = binary;
		this.title = title;
		this.description = description;
	}

	public String getNullableJavaType() {
		return RestNaming.nullableType(javaType);
	}
}
