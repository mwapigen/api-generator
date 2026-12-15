package online.hegner.mwapigen.apigen.rest;

import java.util.List;

import lombok.Getter;

@Getter
public class RestModule {

	private final String moduleId;
	private final String packageSuffix;
	private final String base;
	private final List<RestOperation> operations;
	private final List<RestModelClass> models;

	public RestModule(String moduleId, String packageSuffix, String base,
			List<RestOperation> operations, List<RestModelClass> models) {
		this.moduleId = moduleId;
		this.packageSuffix = packageSuffix;
		this.base = base;
		this.operations = operations;
		this.models = models;
	}
}
