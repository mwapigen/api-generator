package {{PACKAGE}}.common;

public interface {{PREFIX}}ContainsPageRef {
	public {{PREFIX}}PageRef toPageRef();

	public default {{PREFIX}}PageTitle toPageTitle() {
		return toPageRef().getTitle();
	}
}
