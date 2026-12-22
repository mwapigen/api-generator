package {{PACKAGE}}.action.common;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

/**
 * A generated enum-valued module parameter and its target module.
 */
@RequiredArgsConstructor
@Getter
@ToString
@EqualsAndHashCode
public class Submodule<KEY extends Enum<?>, MODULE extends Module<?>> {

	private final KEY key;
	private final MODULE value;
}
