package {{PACKAGE}}.responses;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class {{PREFIX}}UserrightsResponse extends {{PREFIX}}AnyJson implements {{PREFIX}}IResponse<{{PREFIX}}UserrightsResponse> {

	@Override
	public void validate() {

	}

}
