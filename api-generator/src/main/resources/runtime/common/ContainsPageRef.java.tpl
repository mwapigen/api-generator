package {{PACKAGE}}.common;

public interface ContainsPageRef {
	public PageRef toPageRef();

	public default PageTitle toPageTitle() {
		return toPageRef().getTitle();
	}
}
