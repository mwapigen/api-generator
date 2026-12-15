package {{PACKAGE}}.common;

import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
import org.apache.hc.core5.http.io.support.ClassicRequestBuilder;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Shared HTTP transport used by both the Action API and REST API executors.
 * Owns the HTTP client, retry policy, and OAuth bearer configuration.
 */
public class {{PREFIX}}HttpTransport implements Closeable {

	private final {{PACKAGE}}.{{PREFIX}}Site site;
	private final String oauthToken;
	private final CloseableHttpClient client;
	private final boolean closeClient;
	private final {{PREFIX}}RetryStrategy retryStrategy;
	private volatile @Nullable ObjectMapper json;

	public {{PREFIX}}HttpTransport({{PACKAGE}}.{{PREFIX}}Site site, String oauthToken,
			CloseableHttpClient client, boolean closeClient, {{PREFIX}}RetryStrategy retryStrategy) {
		this.site = Objects.requireNonNull(site, "site");
		this.oauthToken = oauthToken;
		this.client = Objects.requireNonNull(client, "client");
		this.closeClient = closeClient;
		this.retryStrategy = Objects.requireNonNull(retryStrategy, "retryStrategy");
	}

	public static CloseableHttpClient defaultClient() {
		return HttpClients.custom()
			.setUserAgent("mediawiki-api-client")
			.setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
				.setMaxConnTotal(20)
				.build())
			.build();
	}

	public {{PACKAGE}}.{{PREFIX}}Site site() {
		return site;
	}

	public {{PREFIX}}RetryStrategy retryStrategy() {
		return retryStrategy;
	}

	public ObjectMapper json() {
		var mapper = json;
		if(mapper == null) {
			synchronized(this) {
				mapper = json;
				if(mapper == null) {
					mapper = JsonMapper.builder().build();
					json = mapper;
				}
			}
		}
		return mapper;
	}

	/** applies shared request settings (UTF-8 and optional bearer auth) */
	public void applyDefaults(ClassicRequestBuilder builder) {
		builder.setCharset(StandardCharsets.UTF_8);
		if(oauthToken != null && !oauthToken.isBlank())
			builder.setHeader("Authorization", "Bearer "+oauthToken);
	}

	/** sends one request through the shared client */
	public <T> T send(ClassicHttpRequest request, HttpClientResponseHandler<T> handler) throws IOException {
		return client.execute(request, handler);
	}

	/** runs an operation through the configured retry policy */
	public <T> @Nullable T execute(Callable<T> action, Consumer<{{PREFIX}}Retry.RetryContext> onFailure) throws Exception {
		return retryStrategy.execute(action, onFailure);
	}

	/** closes the client only when this transport owns it */
	@Override
	public void close() throws IOException {
		if(closeClient)
			client.close();
	}
}
