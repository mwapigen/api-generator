package online.hegner.mwapigen.apigen.fetch;

import java.io.IOException;

import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.support.ClassicRequestBuilder;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

public class Fetcher {

	public static final ObjectMapper JSON = JsonMapper.builder().build();

	public static String getJson(String url) {
		try (var client = HttpClients.createDefault()) {
			ClassicHttpRequest get = ClassicRequestBuilder.get(url)
				// Wikimedia wikis reject requests without a User-Agent with 403
				.setHeader("User-Agent",
					"mediawiki-api-generator/" + online.hegner.mwapigen.apigen.Config.GENERATOR_VERSION
					+ " (https://github.com/hegner/mediawiki-api-generator)")
				.build();
			return client.execute(get, resp -> {
				var entity = resp.getEntity();
				var body = entity == null ? ""
					: EntityUtils.toString(entity, Integer.MAX_VALUE);
				if (resp.getCode() >= 400) {
					var snippet = body.length() > 200 ? body.substring(0, 200) : body;
					throw new IOException("HTTP " + resp.getCode() + " fetching " + url
						+ (snippet.isBlank() ? "" : ": " + snippet));
				}
				return body;
			});
		} catch (IOException e) {
			throw new RuntimeException("Failed to fetch " + url, e);
		}
	}

	public static <T> T parseJson(String json, Class<T> type) {
		return JSON.readValue(json, type);
	}

	public static <T> T fetch(String url, Class<T> type) {
		return parseJson(getJson(url), type);
	}
}
