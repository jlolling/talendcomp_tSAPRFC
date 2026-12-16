package de.jlo.talendcomp.sap.http;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.apache.commons.text.StringEscapeUtils;
import org.apache.http.Header;
import org.apache.http.HttpEntity;
import org.apache.http.HttpHost;
import org.apache.http.HttpRequest;
import org.apache.http.auth.AuthScope;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.apache.http.client.AuthCache;
import org.apache.http.client.CredentialsProvider;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.protocol.HttpClientContext;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.auth.BasicScheme;
import org.apache.http.impl.client.BasicAuthCache;
import org.apache.http.impl.client.BasicCredentialsProvider;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class HttpClient {
	
	private static final Logger LOG = LogManager.getLogger(HttpClient.class);
	private int statusCode = 0;
	private String statusMessage = null;
	private int maxRetriesInCaseOfErrors = 3;
	private int currentAttempt = 0;
	private long waitMillisAfterError = 2000l;
	private CloseableHttpClient closableHttpClient = null;
	private HttpClientContext context = null;
	private BufferedReader responseContentReader = null;
	private CloseableHttpResponse httpResponse = null;
	private Header[] responseHeader = null;
	private final static ObjectMapper objectMapper = new ObjectMapper();
	private HttpRequest currentRequest = null;
	private String baseUrl = null;
	private String user;
	private String password;
	private int timeout = 0;
	private int socketTimeout = 0;
	private int countQueryRuns = 0;
	private int maxQueriesBeforeReconnect = 2;
	private InputStream contentInputStream = null;
	
	public HttpClient(String baseUrl, String user, String password, int timeout, int socketTimeout) throws Exception {
		if (baseUrl == null || baseUrl.trim().isEmpty()) {
			throw new Exception("baseUrl cannot be null or empty");
		}
		if (baseUrl.endsWith("/") == false) {
			baseUrl = baseUrl + "/";
		}
		this.baseUrl = baseUrl;
		this.user = user;
		this.password = password;
		this.timeout = timeout;
		this.socketTimeout = socketTimeout;
		createCloseableClient();
	}
	
	/**
	 * Creates an independent client for the same service. A client can only read one response at a time.
	 */
	HttpClient createNewInstance() throws Exception {
		return new HttpClient(baseUrl, user, password, timeout, socketTimeout);
	}
	
	public void reconnect() throws Exception {
		closeClient();
		createCloseableClient();
	}
	
	private HttpEntity buildEntity(JsonNode node) throws UnsupportedEncodingException {
		if (node != null && node.isNull() == false && node.isMissingNode() == false) {
			HttpEntity entity = new StringEntity(node.toString(), "UTF-8");
			return entity;
		} else {
			return null;
		}
	}
	
	/**
	 * Executes the request. Transport errors and server errors (5xx) are retried,
	 * client errors (3xx/4xx) are not. The payload is never written to logs or
	 * exception messages because it contains the SAP password.
	 */
	private BufferedReader execute(HttpPost request, boolean expectResponse) throws Exception {
		currentRequest = request;
		responseContentReader = null;
		for (currentAttempt = 0; currentAttempt <= maxRetriesInCaseOfErrors; currentAttempt++) {
			if (Thread.currentThread().isInterrupted()) {
				throw new InterruptedException("Request interrupted before sending: " + request.getURI());
			}
			HttpEntity entity = null;
			try {
				if (context != null) {
					httpResponse = closableHttpClient.execute(request, context);
				} else {
					httpResponse = closableHttpClient.execute(request);
				}
				statusCode = httpResponse.getStatusLine().getStatusCode();
				entity = httpResponse.getEntity();
				responseHeader = httpResponse.getAllHeaders();
			} catch (IOException | RuntimeException e) {
				// transport failure: retry if attempts are left
				if (currentAttempt < maxRetriesInCaseOfErrors) {
					LOG.warn("POST request: " + request.getURI() + " failed (" + (currentAttempt + 1) + ". attempt, " + (maxRetriesInCaseOfErrors - currentAttempt) + " retries left). " + e.getMessage() + "\n   Waiting " + waitMillisAfterError + "ms and retry request.", e);
					releaseCurrentConnections();
					Thread.sleep(waitMillisAfterError);
					continue;
				}
				throw new Exception(e.getMessage() + "\n   No retry left, max: " + maxRetriesInCaseOfErrors + ".\n   URL: " + request.getURI(), e);
			}
			if (statusCode >= 300) {
				String rawErrorMessage = entity != null ? EntityUtils.toString(entity) : "";
				String actualErrorMessage = rawErrorMessage;
				Header contentType = httpResponse.getFirstHeader("Content-Type");
				if (contentType != null && contentType.getValue() != null) {
					if (contentType.getValue().contains("html")) {
						actualErrorMessage = extractMessageFromHtml(rawErrorMessage);
					} else if (contentType.getValue().contains("json")) {
						actualErrorMessage = extractMessageFromJson(rawErrorMessage);
					}
				}
				releaseCurrentConnections();
				String message = "Code: " + statusCode + ", message: " + actualErrorMessage;
				if (statusCode >= 500 && currentAttempt < maxRetriesInCaseOfErrors) {
					LOG.warn("POST request: " + request.getURI() + " returned server error (" + (currentAttempt + 1) + ". attempt). " + message + "\n   Waiting " + waitMillisAfterError + "ms and retry request.");
					Thread.sleep(waitMillisAfterError);
					continue;
				}
				throw new Exception(message + "\n   URL: " + request.getURI());
			}
			if (expectResponse) {
				if (entity == null) {
					throw new Exception("Response without content for " + request.getURI());
				}
				// the charset is taken from the Content-Type header, UTF-8 is the default
				Charset charset = StandardCharsets.UTF_8;
				ContentType contentType = ContentType.getOrDefault(entity);
				if (contentType.getCharset() != null) {
					charset = contentType.getCharset();
				}
				contentInputStream = entity.getContent();
				responseContentReader = new BufferedReader(new InputStreamReader(contentInputStream, charset));
			}
			return responseContentReader;
		}
		throw new Exception("Request failed without result: " + request.getURI());
	}

	/**
	 * Builds a copy of the payload for logging with the SAP password masked
	 */
	static String redactedPayload(JsonNode payload) {
		if (payload == null) {
			return "";
		}
		JsonNode copy = payload.deepCopy();
		JsonNode destination = copy.get("destination");
		if (destination instanceof ObjectNode && destination.has("password")) {
			((ObjectNode) destination).put("password", "***");
		}
		return copy.toString();
	}
	
	public String getResponseHeaderValue(String headerName) {
		if (responseHeader == null) {
			return null;
		}
		for (Header h : responseHeader) {
			if (h.getName().equalsIgnoreCase(headerName)) {
				return h.getValue();
			}
		}
		return null;
	}

	public BufferedReader getResponseContentReader() {
		if (responseContentReader == null) {
			throw new IllegalStateException("response content reader is null. No query was executed before or query has been failed");
		}
		return responseContentReader;
	}
	
	public BufferedReader query(JsonNode requestNode, boolean useTestMode, int countTestRecords, int timeout) throws Exception {
		if (countQueryRuns == maxQueriesBeforeReconnect) {
			reconnect();
			countQueryRuns = 0;
		}
		String path = "tableinput";
		if (useTestMode) {
			path = path + "?testrows=" + countTestRecords;
		}
		countQueryRuns++;
		return post(path, requestNode, true, timeout);
	}

	/**
	 * @param timeout read timeout in seconds, 0 means no limit
	 */
	public void sapping(JsonNode destinationNode, int timeout) throws Exception {
		BufferedReader resultReader = post("sap-ping", destinationNode, false, timeout);
		releaseCurrentConnections();
		if (resultReader != null) {
			resultReader.close();
		}
	}
	
	/**
	 * @param timeout read timeout in seconds
	 */
	private BufferedReader post(String path, JsonNode payload, boolean expectResponse, int timeout) throws Exception {
		createCloseableClient(); // does nothing if the client is still open
		String url = baseUrl + path;
		if (LOG.isDebugEnabled()) {
			LOG.debug("POST " + url + " body: " + redactedPayload(payload));
		}
        HttpPost request = new HttpPost(url);
        RequestConfig config = request.getConfig();
        if (config == null) {
        	config = RequestConfig.custom().setSocketTimeout(timeout * 1000).build();
        	request.setConfig(config);
        }
        request.addHeader("Connection", "Keep-Alive");
        request.addHeader("Keep-Alive", "timeout=60, max=0");
        if (payload != null) {
            request.setEntity(buildEntity(payload));
            request.addHeader("Accept", "application/json");
            request.addHeader("Content-Type", "application/json;charset=UTF-8");
        }
        return execute(request, expectResponse);
	}

	private CloseableHttpClient createCloseableClient() throws Exception {
        CredentialsProvider credsProvider = new BasicCredentialsProvider();
        if (closableHttpClient == null) {
            if (user != null && user.trim().isEmpty() == false) {
        		URL url = new URI(baseUrl).toURL();
                credsProvider.setCredentials(
                        AuthScope.ANY,
                        new UsernamePasswordCredentials(user, password));
                RequestConfig requestConfig = RequestConfig.custom()
                        .setSocketTimeout(socketTimeout + 1000)
                        .setConnectTimeout(timeout)
                        .setConnectionRequestTimeout(timeout)
                        .setRedirectsEnabled(true)
                        .setRelativeRedirectsAllowed(false)
                        .setAuthenticationEnabled(true)
                        .build();
                AuthCache authCache = new BasicAuthCache();
                HttpHost httpHost = new HttpHost(url.getHost(), url.getPort());
                authCache.put(httpHost, new BasicScheme());
                context = HttpClientContext.create();
                context.setCredentialsProvider(credsProvider);
                context.setAuthCache(authCache);
                CloseableHttpClient client = HttpClients.custom()
                        .setDefaultCredentialsProvider(credsProvider)
                        .setDefaultRequestConfig(requestConfig)
                        .build();
            	closableHttpClient = client;
                return client;
            } else {
                RequestConfig requestConfig = RequestConfig.custom()
                        .setSocketTimeout(socketTimeout + 1000)
                        .setConnectTimeout(timeout)
                        .setConnectionRequestTimeout(timeout)
                        .setRedirectsEnabled(true)
                        .setRelativeRedirectsAllowed(true)
                        .build();
                CloseableHttpClient client = HttpClients.custom()
                        .setDefaultRequestConfig(requestConfig)
                        .build();
            	closableHttpClient = client;
                return client;
            }
        } else {
        	return closableHttpClient;
        }
	}

	public int getStatusCode() {
		return statusCode;
	}

	public String getStatusMessage() {
		return statusMessage;
	}

	public int getMaxRetriesInCaseOfErrors() {
		return maxRetriesInCaseOfErrors;
	}

	public void setMaxRetriesInCaseOfErrors(Integer maxRetriesInCaseOfErrors) {
		if (maxRetriesInCaseOfErrors != null) {
			this.maxRetriesInCaseOfErrors = maxRetriesInCaseOfErrors;
		}
	}

	public int getCurrentAttempt() {
		return currentAttempt;
	}

	public long getWaitMillisAfterError() {
		return waitMillisAfterError;
	}

	public void setWaitMillisAfterError(Long waitMillisAfterError) {
		if (waitMillisAfterError != null) {
			this.waitMillisAfterError = waitMillisAfterError;
		}
	}

	public void closeClient() {
		releaseCurrentConnections();
		if (closableHttpClient != null) {
			try {
				closableHttpClient.close();
				closableHttpClient = null;
			} catch (IOException e) {
				// ignore
			}
		}
		if (contentInputStream != null) {
			try {
				contentInputStream.close();
				contentInputStream = null;
			} catch (Throwable t) {}
		}
		if (responseContentReader != null) {
			try {
				responseContentReader.close();
				responseContentReader = null;
			} catch (Throwable t) {}
		}
	}
	
	public void releaseCurrentConnections() {
		if (responseContentReader != null) {
			try {
				responseContentReader.close();
				responseContentReader = null;
			} catch (Exception e) {
				// ignore
			}
		}
		if (httpResponse != null) {
	    	try {
	        	httpResponse.close();
	        	httpResponse = null;
	    	} catch (Exception ce) {
	    		// ignore
	    	}
		}
		if (currentRequest instanceof HttpPost) {
	    	try {
	    		((HttpPost) currentRequest).releaseConnection();
	    	} catch (Exception ce) {
	    		// ignore
	    	}
		}
	}

	public CloseableHttpClient getClosableHttpClient() {
		return closableHttpClient;
	}

	public void setClosableHttpClient(CloseableHttpClient closableHttpClient) {
		this.closableHttpClient = closableHttpClient;
	}
	
	public static String extractMessageFromHtml(String htmlResponse) {
		String start = "<th>MESSAGE:</th><td>";
		String stop = "</td></tr>";
		int p1 = htmlResponse.indexOf(start);
		if (p1 > 0) {
			p1 = p1 + start.length();
			int p2 = htmlResponse.indexOf(stop, p1);
			if (p2 > 0) {
				String message = htmlResponse.substring(p1, p2);
				System.out.println(message);
				return StringEscapeUtils.escapeHtml4(message);
			}
		}
		return htmlResponse;
	}
	
	public static String extractMessageFromJson(String jsonMessage) {
		try {
			ObjectNode doc = (ObjectNode) objectMapper.readTree(jsonMessage);
			JsonNode mn = doc.get("message");
			if (mn != null) {
				return StringEscapeUtils.unescapeXml(mn.asText());
			} else {
				return jsonMessage;
			}
		} catch (IOException e) {
			return jsonMessage;
		}
	}

	public int getMaxQueriesBeforeReconnect() {
		return maxQueriesBeforeReconnect;
	}

	public void setMaxQueriesBeforeReconnect(int maxQueriesBeforeReconnect) {
		this.maxQueriesBeforeReconnect = maxQueriesBeforeReconnect;
	}

	public InputStream getContentInputStream() {
		return contentInputStream;
	}

}
