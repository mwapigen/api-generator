package online.hegner.mwapigen.apigen.rest;

import java.util.List;

import lombok.Getter;

@Getter
public class RestModelClass {

	private final String name;
	private final String packageSuffix;
	private final String description;
	private final List<RestField> fields;
	private final List<String> imports;

	public RestModelClass(String name, String packageSuffix, String description, List<RestField> fields) {
		this(name, packageSuffix, description, fields, List.of());
	}

	public RestModelClass(String name, String packageSuffix, String description, List<RestField> fields,
			List<String> imports) {
		this.name = name;
		this.packageSuffix = packageSuffix;
		this.description = description;
		this.fields = fields;
		this.imports = imports;
	}
}
