package {{PACKAGE}}.action.responses;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import tools.jackson.databind.JsonNode;

/**
 * One user from {@code list=allusers}, {@code list=users} or
 * {@code prop=revisions}/{@code list=recentchanges} user data. See
 * <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQueryAllUsers.php">includes/Api/ApiQueryAllUsers.php</a>.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}User extends {{PREFIX}}AnyJson {

	private @Nullable Long userid;
	private @Nullable String name;
	private @Nullable List<String> groups;
	private @Nullable List<String> implicitgroups;
	private @Nullable Long editcount;
	private @Nullable Instant registration;
	private @Nullable Boolean missing;
	private @Nullable Boolean invalid;
	private @Nullable Boolean locked;
	private @Nullable JsonNode blockinfo;
}
