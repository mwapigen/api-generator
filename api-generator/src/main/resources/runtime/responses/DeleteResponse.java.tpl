package {{PACKAGE}}.responses;

import {{PACKAGE}}.common.AnyJson;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DeleteResponse extends AnyJson implements IResponse<DeleteResponse> {

	@Override
	public void validate() {
	}

}
