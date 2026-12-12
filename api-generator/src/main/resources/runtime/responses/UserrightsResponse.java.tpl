package {{PACKAGE}}.responses;

import {{PACKAGE}}.common.AnyJson;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UserrightsResponse extends AnyJson implements IResponse<UserrightsResponse> {

	@Override
	public void validate() {

	}

}
