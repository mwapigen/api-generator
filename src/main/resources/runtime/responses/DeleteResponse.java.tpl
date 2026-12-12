package {{PACKAGE}}.responses;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class {{PREFIX}}DeleteResponse extends {{PREFIX}}AnyJson implements {{PREFIX}}IResponse<{{PREFIX}}DeleteResponse> {

	@Override
	public void validate() {
	}

}
