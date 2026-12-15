package online.hegner.mwapigen.apigen.rest;

import java.util.List;

import lombok.Getter;

@Getter
public class RestBody {

	public enum Kind { JSON, FORM, MULTIPART }

	private final Kind kind;
	private final boolean required;
	private final String javaType;
	private final List<RestParameter> fields;

	public RestBody(Kind kind, boolean required, String javaType, List<RestParameter> fields) {
		this.kind = kind;
		this.required = required;
		this.javaType = javaType;
		this.fields = fields;
	}

	public boolean isKindJson() { return kind == Kind.JSON; }
	public boolean isKindForm() { return kind == Kind.FORM; }
	public boolean isKindMultipart() { return kind == Kind.MULTIPART; }

	public String getNullableJavaType() {
		return javaType == null ? null : RestNaming.nullableType(javaType);
	}
}
