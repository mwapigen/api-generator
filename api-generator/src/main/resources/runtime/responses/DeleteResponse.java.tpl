package {{PACKAGE}}.api.responses;

import {{PACKAGE}}.api.model.AnyJson;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DeleteResponse extends AnyJson implements IResponse<DeleteResponse> {

	@Override
	public void validate() {
	}

}
