package {{PACKAGE}}.common;

import {{PACKAGE}}.common.{{PREFIX}}NS;
import lombok.NonNull;

public interface {{PREFIX}}PageRefCreator {

	public {{PREFIX}}PageRef createPageRef(int pageid, @NonNull String title);

	public {{PREFIX}}PageRef createPageRef(int pageid, @NonNull {{PREFIX}}PageTitle title);

	public {{PREFIX}}PageRef createPageRef(@NonNull String title);

	public {{PREFIX}}PageRef createPageRef(int pageid);

	public {{PREFIX}}PageRef createPageRef(@NonNull {{PREFIX}}PageTitle title);

	public {{PREFIX}}PageRef createPageRef(@NonNull {{PREFIX}}NS ns, @NonNull String name);
}
