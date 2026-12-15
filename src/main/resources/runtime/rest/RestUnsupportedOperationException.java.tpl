package {{PACKAGE}}.rest;

import {{PACKAGE}}.{{PREFIX}}Site;
import {{PACKAGE}}.common.{{PREFIX}}Exceptions.{{PREFIX}}ApiRuntimeException;
import lombok.Getter;

@Getter
public class {{PREFIX}}RestUnsupportedOperationException extends {{PREFIX}}ApiRuntimeException {
	private final String operation;
	private final {{PREFIX}}Site site;

	public {{PREFIX}}RestUnsupportedOperationException(String operation, {{PREFIX}}Site site) {
		super("REST operation "+operation+" is not supported by site "+site);
		this.operation = operation;
		this.site = site;
	}
}
