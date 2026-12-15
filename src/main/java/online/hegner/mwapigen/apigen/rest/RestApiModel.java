package online.hegner.mwapigen.apigen.rest;

import java.util.List;

import lombok.Getter;

@Getter
public class RestApiModel {

	public static RestApiModel empty() {
		return new RestApiModel(List.of());
	}

	private final List<RestModule> modules;

	public RestApiModel(List<RestModule> modules) {
		this.modules = modules;
	}
}
