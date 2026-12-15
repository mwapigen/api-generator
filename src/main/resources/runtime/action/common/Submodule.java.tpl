package {{PACKAGE}}.action.common;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

@RequiredArgsConstructor
@Getter
@ToString
@EqualsAndHashCode
public class {{PREFIX}}Submodule<KEY extends Enum<?>, MODULE extends {{PREFIX}}Module> {

	private final KEY key;
	private final MODULE value;
}
