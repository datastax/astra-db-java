package com.datastax.astra.client.core.http;

/*-
 * #%L
 * Data API Java Client
 * --
 * Copyright (C) 2024 DataStax
 * --
 * Licensed under the Apache License, Version 2.0
 * You may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * 
 *   http://www.apache.org/licenses/LICENSE-2.0
 * 
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * #L%
 */

import com.datastax.astra.client.core.options.DataAPIClientOptions;
import com.datastax.astra.internal.utils.Assert;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

/**
 * Options to set up http Client.
 */
@Setter
@Accessors(fluent = true, chain = true)
public class HttpClientOptions implements Cloneable {

    // --------------------------------------------
    // ----------------- HEADERS  -----------------
    // --------------------------------------------

    /** Default caller name. */
    public static final Caller DEFAULT_CALLER = new Caller("astra-db-java",
            DataAPIClientOptions.class.getPackage().getImplementationVersion() != null ?
            DataAPIClientOptions.class.getPackage().getImplementationVersion() : "dev");

    /** Add headers to db calls. */
    List<Caller> callers = new ArrayList<>();

    /**
     * Add a caller.
     *
     * @param caller
     *      caller to add.
     */
    public void addCaller(Caller caller) {
        Assert.notNull(caller, "caller");
        Assert.hasLength(caller.getName(), caller.getVersion());
        callers.add(caller);
    }

    /**
     * Gets callers
     *
     * @return value of callers
     */
    public List<Caller> getCallers() {
        return callers;
    }

    // --------------------------------------------
    // ----------------- RETRIES  -----------------
    // --------------------------------------------

    /** Default retry count. */
    public static final int DEFAULT_RETRY_COUNT = 1;

    /** Default retry delay. */
    public static final int DEFAULT_RETRY_DELAY_MILLIS = 100;

    /**
     * Enable retry count.
     */
    int retryCount = DEFAULT_RETRY_COUNT;

    /**
     * How much to wait in between 2 calls.
     */
    Duration retryDelay = Duration.ofMillis(DEFAULT_RETRY_DELAY_MILLIS);

    /**
     * Set the number of retries and the delay between each retry.
     *
     * @param i
     *      number of retries
     * @param duration
     *      delay between each retry
     * @return
     *      this
     */
    public HttpClientOptions httpRetries(int i, Duration duration) {
        this.retryCount = i;
        this.retryDelay = duration;
        return this;
    }

    /**
     * Gets retryCount
     *
     * @return value of retryCount
     */
    public int getRetryCount() {
        return retryCount;
    }

    /**
     * Gets retryDelay
     *
     * @return value of retryDelay
     */
    public Duration getRetryDelay() {
        return retryDelay;
    }

    // --------------------------------------------
    // ------------- HTTP PROTOCOL ----------------
    // --------------------------------------------

    /**
     * Moving to HTTP/2.
     */
    HttpClient.Version httpVersion = HttpClient.Version.HTTP_2;

    /**
     * Redirect
     */
    HttpClient.Redirect httpRedirect = HttpClient.Redirect.NORMAL;

    /**
     * The http client could work through a proxy.
     */
    HttpProxy httpProxy;

    /**
     * Custom executor for the HTTP client.
     */
    Executor httpExecutor;

    /**
     * Custom HTTP client instance.
     */
    HttpClient httpClient;

    /**
     * Clients built from these options, keyed by the settings fixed at build time (version, redirect,
     * proxy, connect timeout, executor). The map is shared by reference with clones, so
     * Database, Collection and Table derived from the same options reuse a single {@link HttpClient}.
     */
    private final Map<List<Object>, HttpClient> sharedClients = new ConcurrentHashMap<>();

    /**
     * Return the shared {@link HttpClient} matching these options, creating it on first use.
     * A user-provided {@link #getHttpClient()} always takes precedence.
     *
     * @param connectTimeoutMillis
     *      connect timeout applied when the client is built
     * @return
     *      the shared http client
     */
    public HttpClient getOrCreateHttpClient(long connectTimeoutMillis) {
        return getOrCreateHttpClient(this, connectTimeoutMillis);
    }

    /**
     * Return the shared {@link HttpClient} for the settings of {@code effective}, cached in this instance.
     * Used when a call overrides the http options: the override is resolved against the cache of the
     * original options so that no new client is built per request.
     *
     * @param effective
     *      options providing the client settings
     * @param connectTimeoutMillis
     *      connect timeout applied when the client is built
     * @return
     *      the shared http client
     */
    public HttpClient getOrCreateHttpClient(HttpClientOptions effective, long connectTimeoutMillis) {
        if (effective.httpClient != null) {
            return effective.httpClient;
        }
        List<Object> key = Arrays.asList(effective.httpVersion, effective.httpRedirect,
                effective.httpProxy != null ? effective.httpProxy.getHostname() : null,
                effective.httpProxy != null ? effective.httpProxy.getPort() : null,
                connectTimeoutMillis, effective.httpExecutor);
        return sharedClients.computeIfAbsent(key, k -> {
            HttpClient.Builder builder = HttpClient.newBuilder()
                    .version(effective.httpVersion)
                    .followRedirects(effective.httpRedirect)
                    .connectTimeout(Duration.ofMillis(connectTimeoutMillis));
            if (effective.httpProxy != null) {
                builder.proxy(ProxySelector.of(new InetSocketAddress(
                        effective.httpProxy.getHostname(), effective.httpProxy.getPort())));
            }
            if (effective.httpExecutor != null) {
                builder.executor(effective.httpExecutor);
            }
            return builder.build();
        });
    }

    /**
     * Gets httpVersion
     *
     * @return value of httpVersion
     */
    public HttpClient.Version getHttpVersion() {
        return httpVersion;
    }

    /**
     * Gets httpRedirect
     *
     * @return value of httpRedirect
     */
    public HttpClient.Redirect getHttpRedirect() {
        return httpRedirect;
    }

    /**
     * Gets proxy
     *
     * @return value of proxy
     */
    public HttpProxy getHttpProxy() {
        return httpProxy;
    }

    /**
     * Gets httpExecutor
     *
     * @return value of httpExecutor
     */
    public Executor getHttpExecutor() {
        return httpExecutor;
    }

    /**
     * Gets httpClient
     *
     * @return value of httpClient
     */
    public HttpClient getHttpClient() {
        return httpClient;
    }

    // --------------------------------------------
    // ------------- INITIALIZATION ---------------
    // --------------------------------------------

    /**
     * Default constructor.
     */
    public HttpClientOptions() {
        callers.add(DEFAULT_CALLER);
    }

    /** {@inheritDoc} */
    @Override
    public HttpClientOptions clone() {
        try {
            HttpClientOptions cloned = (HttpClientOptions) super.clone();
            // Deep copy of mutable fields
            cloned.callers = new ArrayList<>(this.callers);
            cloned.retryDelay = this.retryDelay != null ? Duration.ofMillis(this.retryDelay.toMillis()) : null;
            cloned.httpProxy = this.httpProxy != null ? this.httpProxy.clone() : null;
            cloned.httpExecutor = this.httpExecutor;
            cloned.httpClient = this.httpClient;

            return cloned;
        } catch (CloneNotSupportedException e) {
            throw new AssertionError("Cloning not supported", e);
        }
    }


}
