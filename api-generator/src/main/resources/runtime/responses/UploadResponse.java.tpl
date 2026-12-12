package {{PACKAGE}}.responses;

import {{PACKAGE}}.common.AnyJson;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UploadResponse extends AnyJson implements IResponse<UploadResponse> {

	@Override
	public void validate() {
	}

}
