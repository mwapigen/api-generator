package online.hegner.mwapigen.apigen.fetch;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class DTOTest {

	@Test
	void parsesEnumArrayType() {
		// paraminfo "type" can be a JSON array of allowed values → ENUM
		var json = """
			{"name":"useskin","type":["vector-2022","monobook"],"required":false}
			""";
		var p = Fetcher.parseJson(json, DTOs.GenAPIParameter.class);
		assertEquals(DTOs.GenAPIParameter.GenAPIParameterType.ENUM, p.getType());
		assertEquals(List.of("vector-2022", "monobook"), p.getEnumValues());
	}

	@Test
	void parsesScalarType() {
		var json = """
			{"name":"pageid","type":"integer","required":false}
			""";
		var p = Fetcher.parseJson(json, DTOs.GenAPIParameter.class);
		assertEquals(DTOs.GenAPIParameter.GenAPIParameterType.INTEGER, p.getType());
	}

	@Test
	void parsesSubmodules() {
		var json = """
			{"name":"prop","type":["info","revisions"],"submodules":{"info":"query+info","revisions":"query+revisions"},"submoduleparamprefix":null}
			""";
		var p = Fetcher.parseJson(json, DTOs.GenAPIParameter.class);
		assertEquals("query+info", p.getSubmodules().get("info"));
		assertEquals(2, p.getEnumValues().size());
	}
}
