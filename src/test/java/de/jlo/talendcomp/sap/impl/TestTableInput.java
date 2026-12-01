package de.jlo.talendcomp.sap.impl;

import static org.junit.Assert.assertEquals;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Assume;
import org.junit.Test;

import de.jlo.talendcomp.sap.http.HttpClient;
import de.jlo.talendcomp.sap.http.TableInputImpl;

public class TestTableInput {
	
	private Map<String, Object> globalMap = new HashMap<>();

	private static final String PROXY_HOST = "localhost";
	private static final int PROXY_PORT = 9999;

	/**
	 * The tests ping and testQueryInTestMode need a running SAPRFCProxyServer in test mode
	 * (SAPRFCProxyServer/start-testmode.sh with sapjco3-mock 0.3 or later and its example data).
	 * Without a running server these tests are skipped.
	 */
	private static void assumeProxyServerRunning() {
		boolean running = false;
		try (Socket socket = new Socket()) {
			socket.connect(new InetSocketAddress(PROXY_HOST, PROXY_PORT), 1000);
			running = true;
		} catch (Exception e) {
			running = false;
		}
		Assume.assumeTrue("SAPRFCProxyServer is not running at " + PROXY_HOST + ":" + PROXY_PORT + ", start it with start-testmode.sh", running);
	}

	/**
	 * Creates a destination with the application server, client and user of the
	 * example configuration of sapjco3-mock (example/sapjco-mock.properties)
	 */
	public void testSetupDummyHttpConnection() throws Exception {
		assumeProxyServerRunning();
		String user = "user";
		String password = "secret";
		String url = "http://" + PROXY_HOST + ":" + PROXY_PORT;
		de.jlo.talendcomp.sap.Driver driver = de.jlo.talendcomp.sap.DriverManager.getInstance().getDriverService(url, user, password);
	    de.jlo.talendcomp.sap.ConnectionProperties properties = null;
	    properties = new de.jlo.talendcomp.sap.ApplicationServerProperties()
				.setClient("100")
				.setHost("sapapp.mock.local")
				.setLanguage("EN")
				.setSystemNumber("00")
				.setUser("TESTUSER")
				.setPassword("Test1234!");
		de.jlo.talendcomp.sap.Destination dest = driver.createDestination(properties);
		globalMap.put("conn", dest);
	}

	@Test
	public void ping() throws Exception {
		testSetupDummyHttpConnection();
		de.jlo.talendcomp.sap.Destination dest = (de.jlo.talendcomp.sap.Destination) globalMap.get("conn");
		dest.ping();
	}
	
	@Test
	public void testQueryInTestMode() throws Exception {
		testSetupDummyHttpConnection();
		// 0 rows: the empty result is sent as "[", "" and "]"
		int[] testrowsList = {0, 1, 3, 1000, 0};
		for (int testrows : testrowsList) {
			de.jlo.talendcomp.sap.Destination dest = (de.jlo.talendcomp.sap.Destination) globalMap.get("conn");
			TableInputImpl ti = (TableInputImpl) dest.createTableInput();
			ti.setUseTestMode(true, testrows);
			ti.setTableName("dummy");
			ti.prepare();
			ti.execute();
			int count = 0;
			while (ti.next()) {
				List<String> row = ti.getCurrentRow();
				// the server creates 10 columns with the values V<row>-<column>
				assertEquals("V" + count + "-9", row.get(9));
				count++;
			}
			assertEquals("wrong number of rows for testrows=" + testrows, testrows, count);
		}
	}

	@Test
	public void testExtractErrorMessage1() {
		String json = "{\"message\":\"&apos;localhost&apos;\"}";
		String expected = "'localhost'";
		String actual = HttpClient.extractMessageFromJson(json);
		assertEquals("wrong extract", expected, actual);
	}
	
	@Test
	public void testExtractErrorMessage2() {
		String json = "{\"message\":\"&lt;localhost&gt;\"}";
		String expected = "<localhost>";
		String actual = HttpClient.extractMessageFromJson(json);
		assertEquals("wrong extract", expected, actual);
	}

}
