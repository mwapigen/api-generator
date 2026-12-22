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
import tools.jackson.databind.InjectableValues;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Shared HTTP transport used by both the Action API and REST API executors.
 * Owns the HTTP client, retry policy, and OAuth bearer configuration.
 */
public class HttpTransport implements Closeable {

	private final {{PACKAGE}}.Site site;
	private final String oauthToken;
	private final CloseableHttpClient client;
	private final boolean closeClient;
	private final RetryStrategy retryStrategy;
	private volatile @Nullable ObjectMapper json;

	/**
	 * Creates a transport around the supplied HTTP client.
	 */
	public HttpTransport({{PACKAGE}}.Site site, String oauthToken,
			CloseableHttpClient client, boolean closeClient, RetryStrategy retryStrategy) {
		this.site = Objects.requireNonNull(site, "site");
		this.oauthToken = oauthToken;
		this.client = Objects.requireNonNull(client, "client");
		this.closeClient = closeClient;
		this.retryStrategy = Objects.requireNonNull(retryStrategy, "retryStrategy");
	}

	/**
	 * Creates a default HTTP client with a shared connection pool.
	 */
	public static CloseableHttpClient defaultClient() {
		return HttpClients.custom()
			.setUserAgent("mediawiki-api-client")
			.setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
				.setMaxConnTotal(20)
				.build())
			.build();
	}

	/**
	 * Returns the site this transport targets.
	 */
	public {{PACKAGE}}.Site site() {
		return site;
	}

	/**
	 * Returns the configured retry strategy.
	 */
	public RetryStrategy retryStrategy() {
		return retryStrategy;
	}

	/**
	 * Returns the shared Jackson mapper configured for this client/transport.
	 */
	public ObjectMapper json() {
		var mapper = json;
		if(mapper == null) {
			synchronized(this) {
				mapper = json;
				if(mapper == null) {
					mapper = JsonMapper.builder()
						.injectableValues(new InjectableValues.Std()
							.addValue({{PACKAGE}}.Site.class, site))
						.build();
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
	public <T> @Nullable T execute(Callable<T> action, Consumer<Retry.RetryContext> onFailure) throws Exception {
		return retryStrategy.execute(action, onFailure);
	}

	/** closes the client only when this transport owns it */
	@Override
	public void close() throws IOException {
		if(closeClient)
			client.close();
	}
}
