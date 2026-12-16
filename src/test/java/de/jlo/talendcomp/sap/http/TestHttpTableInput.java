package de.jlo.talendcomp.sap.http;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.sun.net.httpserver.HttpServer;

import de.jlo.talendcomp.sap.ApplicationServerProperties;
import de.jlo.talendcomp.sap.Destination;
import de.jlo.talendcomp.sap.DriverManager;
import de.jlo.talendcomp.sap.TableInput;

/**
 * Tests the http implementation with a small local service, no SAPRFCProxyServer needed
 */
public class TestHttpTableInput {

	// large enough that a result does not fit into the buffers of client and socket
	private static final int ROWS = 50000;
	private static final String PASSWORD = "secret-4711";
	private HttpServer server;
	private ExecutorService executor;
	private Destination destination;
	private volatile long pingDelay = 0;

	@Before
	public void setup() throws Exception {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		executor = Executors.newCachedThreadPool();
		server.setExecutor(executor);
		server.createContext("/sap-ping", ex -> {
			ex.getRequestBody().readAllBytes();
			try {
				Thread.sleep(pingDelay);
			} catch (InterruptedException e) {
				// server is stopped
			}
			ex.sendResponseHeaders(202, -1);
			ex.close();
		});
		server.createContext("/tableinput", ex -> {
			String request = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			int rows = request.contains("\"SMALL\"") ? 3 : ROWS;
			ex.sendResponseHeaders(200, 0);
			try (OutputStream out = ex.getResponseBody()) {
				StringBuilder sb = new StringBuilder("[\n");
				for (int i = 0; i < rows; i++) {
					sb.append("[\"").append(i).append("\",\"some text to fill the row\"]").append(i < rows - 1 ? ",\n" : "\n");
				}
				out.write(sb.append("]\n").toString().getBytes(StandardCharsets.UTF_8));
			}
		});
		server.start();
		destination = createDestination(null);
	}

	private Destination createDestination(Integer pingTimeout) throws Exception {
		return DriverManager.getInstance()
				.getDriverService("http://" + server.getAddress().getAddress().getHostAddress() + ":" + server.getAddress().getPort(), null, null, pingTimeout)
				.createDestination(new ApplicationServerProperties()
						.setHost("host").setClient("100").setUser("user").setPassword(PASSWORD).setLanguage("EN").setSystemNumber("00"));
	}

	@After
	public void tearDown() {
		destination.close();
		server.stop(0);
		executor.shutdownNow();
	}

	private TableInput query(String table) throws Exception {
		TableInput in = destination.createTableInput();
		in.setReadTimeout(20);
		in.setTableName(table);
		in.addField("A");
		in.addField("B");
		in.prepare();
		in.execute();
		return in;
	}

	@Test(timeout = 60000)
	public void testPingTimeout() throws Exception {
		pingDelay = 1500;
		Exception e = assertThrows(Exception.class, () -> createDestination(1).ping());
		assertTrue(e.getMessage(), e.getMessage().contains("Read timed out"));
		// long enough, no limit and default
		createDestination(10).ping();
		createDestination(0).ping();
		createDestination(null).ping();
		assertThrows(IllegalArgumentException.class, () -> createDestination(-1));
	}

	@Test
	public void testPasswordIsMaskedInDescription() throws Exception {
		TableInput in = query("SMALL");
		assertFalse(in.getFunctionDescription().contains(PASSWORD));
		assertTrue(in.getFunctionDescription().contains("SMALL"));
		// masking must not change the request itself
		assertTrue(((TableInputImpl) in).getRequestNode().toString().contains(PASSWORD));
	}

	@Test(timeout = 60000)
	public void testNestedQueries() throws Exception {
		destination.ping();
		TableInput outer = query("LARGE");
		int count = 0;
		while (outer.next()) {
			assertEquals(String.valueOf(count), outer.getCurrentRow().get(0));
			if (count < 10) {
				TableInput inner = query("SMALL");
				int innerCount = 0;
				while (inner.next()) {
					innerCount++;
				}
				assertEquals(3, innerCount);
			}
			count++;
		}
		assertEquals(ROWS, count);
		assertFalse(outer.next());
	}

	@Test(timeout = 60000)
	public void testExecuteAgain() throws Exception {
		TableInput in = query("SMALL");
		while (in.next()) {}
		in.execute();
		assertTrue(in.next());
	}

}
