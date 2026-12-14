package online.hegner.mwapigen.apigen.model;

/**
 * Lightweight stand-in for the generated {@code Wiki} enum, used while the
 * generator builds its model. Templates render {@code Wiki.<name()>} from it.
 */
public record WikiName(String name) {
	@Override
	public String toString() {
		return name;
	}
}
