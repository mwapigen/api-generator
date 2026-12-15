package online.hegner.mwapigen.apigen.rest;

import java.util.List;

import org.apache.hc.core5.http.Method;

import lombok.Getter;

@Getter
public class RestOperation {

	private final String operationId;
	private final String packageSuffix;
	private final String className;
	private final Method method;
	private final String base;
	private final String path;
	private final String summary;
	private final String description;
	private final List<RestParameter> pathParams;
	private final List<RestParameter> queryParams;
	private final List<RestParameter> headerParams;
	private final RestBody body;
	private final RestResponse response;
	private final List<String> supportedSites;
	private final List<String> modelImports;

	public RestOperation(String operationId, String packageSuffix, String className, Method method, String base, String path,
			String summary, String description, List<RestParameter> pathParams,
			List<RestParameter> queryParams, List<RestParameter> headerParams,
			RestBody body, RestResponse response, List<String> supportedSites) {
		this(operationId, packageSuffix, className, method, base, path, summary, description,
			pathParams, queryParams, headerParams, body, response, supportedSites, List.of());
	}

	public RestOperation(String operationId, String packageSuffix, String className, Method method, String base, String path,
			String summary, String description, List<RestParameter> pathParams,
			List<RestParameter> queryParams, List<RestParameter> headerParams,
			RestBody body, RestResponse response, List<String> supportedSites,
			List<String> modelImports) {
		this.operationId = operationId;
		this.packageSuffix = packageSuffix;
		this.className = className;
		this.method = method;
		this.base = base;
		this.path = path;
		this.summary = summary;
		this.description = description;
		this.pathParams = pathParams;
		this.queryParams = queryParams;
		this.headerParams = headerParams;
		this.body = body;
		this.response = response;
		this.supportedSites = supportedSites;
		this.modelImports = modelImports;
	}

	public boolean hasTitleParam() {
		return pathParams.stream().anyMatch(RestParameter::isTitle);
	}

	public List<RestParameter> getRequiredParams() {
		var required = new java.util.ArrayList<RestParameter>();
		required.addAll(pathParams);
		for(var p : queryParams)
			if(p.isRequired())
				required.add(p);
		for(var p : headerParams)
			if(p.isRequired())
				required.add(p);
		return required;
	}
}
