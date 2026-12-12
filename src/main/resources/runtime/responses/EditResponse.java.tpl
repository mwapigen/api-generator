package {{PACKAGE}}.responses;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import {{PACKAGE}}.common.{{PREFIX}}Exceptions;
import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import {{PACKAGE}}.common.{{PREFIX}}ContainsPageRef;
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class {{PREFIX}}EditResponse extends {{PREFIX}}AnyJson implements {{PREFIX}}IResponse<{{PREFIX}}EditResponse>, {{PREFIX}}ContainsPageRef {
	private String result;
	@JsonUnwrapped
	private {{PREFIX}}PageRef page;
	private String contentmodel;
	private long oldrevid;
	private long newrevid;
	private Instant newtimestamp;
	private boolean watched;

	@Override
	public void validate() {
		if(!"Success".equals(result)) {
			throw new {{PREFIX}}Exceptions.{{PREFIX}}ValidationException("Unsuccessful edit", this);
		}
	}

	@Override
	public {{PREFIX}}PageRef toPageRef() {
		return page;
	}
}
