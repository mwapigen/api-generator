package {{PACKAGE}}.responses;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class {{PREFIX}}UploadResponse extends {{PREFIX}}AnyJson implements {{PREFIX}}IResponse<{{PREFIX}}UploadResponse> {

	@Override
	public void validate() {
	}

}
