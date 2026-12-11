package {{PACKAGE}}.api.responses;

import {{PACKAGE}}.api.model.AnyJson;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UserrightsResponse extends AnyJson implements IResponse<UserrightsResponse> {

	@Override
	public void validate() {

	}

}
