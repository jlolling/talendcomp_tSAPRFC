package de.jlo.talendcomp.sap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import org.talend.core.model.metadata.IMetadataColumn;
import org.talend.core.model.metadata.types.JavaTypesManager;

import de.jlo.talendcomp.javajet.JavaSourceCompiler;
import de.jlo.talendcomp.javajet.JetComponent;
import de.jlo.talendcomp.javajet.mock.FakeConnection;
import de.jlo.talendcomp.javajet.mock.FakeMetadataTable;
import de.jlo.talendcomp.javajet.mock.FakeNode;
import de.jlo.talendcomp.javajet.mock.FakeProcess;

/**
 * Generates the job code of a small job from the real templates (mock-talend-javajet),
 * compiles and runs it against the SAPRFCProxyServer in test mode:
 *
 * <pre>
 * tSAPRFCConnection_1: proxy service http://localhost:9999, application server of the sapjco3-mock example
 * tSAPRFCTableInput_1 --row1--&gt; (collected rows): table MAKT, filter SPRAS = 'E', columns MANDT, MATNR, SPRAS, MAKTX
 * tSAPRFCClose_1
 * </pre>
 *
 * Generating and compiling always runs. Running the job needs the SAPRFCProxyServer in test mode
 * (SAPRFCProxyServer/start-testmode.sh with sapjco3-mock 0.3 or later and its example data),
 * without it the test is skipped.
 */
public class TestTableInputGenerated {

	private static final String PROXY_HOST = "localhost";
	private static final int PROXY_PORT = 9999;

	/**
	 * Implemented by the compiled job class.
	 */
	public interface SapJob {

		Map<String, Object> getGlobalMap();

		/**
		 * @return the rows of row1 as Object[] in schema order
		 */
		List<Object[]> run() throws Exception;

	}

	private static Class<?> jobClass;

	@BeforeClass
	public static void generateJob() {
		Path components = Paths.get("src/main/components");
		JetComponent connection = JetComponent.load(components.resolve("tSAPRFCConnection"));
		JetComponent input = JetComponent.load(components.resolve("tSAPRFCTableInput"));
		JetComponent close = JetComponent.load(components.resolve("tSAPRFCClose"));

		FakeProcess process = new FakeProcess("sap_job");
		FakeNode connNode = process.addNode(connection.createNode("tSAPRFCConnection_1"))
				.setParam("CONNECTION_METHOD", "PROXY_SERVICE")
				.setParam("PROXY_SERVICE_URL", "\"http://" + PROXY_HOST + ":" + PROXY_PORT + "\"")
				.setParam("SERVERTYPE", "APPLICATIONSERVER")
				.setParam("HOSTNAME", "\"sapapp.mock.local\"")
				.setParam("SYSTEMNUMBER", "\"00\"")
				.setParam("CLIENT", "\"100\"")
				.setParam("USERID", "\"TESTUSER\"")
				.setParam("PASSWORD", "\"Test1234!\"");

		FakeMetadataTable schema = new FakeMetadataTable("tSAPRFCTableInput_1")
				.addColumn("MANDT", "id_String")
				.addColumn("MATNR", "id_String")
				.addColumn("SPRAS", "id_String")
				.addColumn("MAKTX", "id_String");
		FakeNode inputNode = process.addNode(input.createNode("tSAPRFCTableInput_1")).setSchema(schema)
				.setParam("CONNECTION", "tSAPRFCConnection_1")
				.setParam("TABLE", "\"MAKT\"")
				.setParam("FILTER", "\"SPRAS = 'E'\"");
		FakeNode target = process.addNode(new FakeNode("tJavaFlex_1", "tJavaFlex"));
		FakeConnection.connect(inputNode, target, "row1");

		FakeNode closeNode = process.addNode(close.createNode("tSAPRFCClose_1"))
				.setParam("CONNECTION", "tSAPRFCConnection_1");

		StringBuilder src = new StringBuilder();
		src.append("package jobgen;\n");
		src.append("public class SapJob implements ").append(SapJob.class.getCanonicalName()).append(" {\n");
		src.append("public final java.util.Map<String, Object> globalMap = new java.util.HashMap<>();\n");
		src.append("public java.util.Map<String, Object> getGlobalMap() { return globalMap; }\n");
		src.append("public static class row1Struct {\n");
		for (IMetadataColumn col : schema.getListColumns()) {
			src.append("  public ").append(JavaTypesManager.getTypeToGenerate(col.getTalendType(), col.isNullable()))
					.append(' ').append(col.getLabel()).append(";\n");
		}
		src.append("}\n");
		src.append("public java.util.List<Object[]> run() throws Exception {\n");
		src.append("java.util.List<Object[]> result = new java.util.ArrayList<>();\n");
		connection.generateAll(connNode).values().forEach(src::append);
		src.append("row1Struct row1 = null;\n");
		// an input component opens the read loop in begin and closes it in end
		src.append(input.generate(JetComponent.BEGIN, inputNode));
		src.append("result.add(new Object[] {");
		for (IMetadataColumn col : schema.getListColumns()) {
			src.append("row1.").append(col.getLabel()).append(", ");
		}
		src.append("});\n");
		src.append(input.generate(JetComponent.END, inputNode));
		close.generateAll(closeNode).values().forEach(src::append);
		src.append("return result;\n");
		src.append("}\n");
		src.append("}\n");
		try {
			jobClass = new JavaSourceCompiler().compile("jobgen.SapJob", src.toString());
		} catch (RuntimeException e) {
			throw new IllegalStateException(e.getMessage() + "\n----- generated job:\n" + withLineNumbers(src.toString()), e);
		}
	}

	private static String withLineNumbers(String source) {
		StringBuilder sb = new StringBuilder();
		String[] lines = source.split("\n");
		for (int i = 0; i < lines.length; i++) {
			sb.append(String.format("%4d ", i + 1)).append(lines[i]).append('\n');
		}
		return sb.toString();
	}

	private static void assumeProxyServerRunning() {
		boolean running;
		try (Socket socket = new Socket()) {
			socket.connect(new InetSocketAddress(PROXY_HOST, PROXY_PORT), 1000);
			running = true;
		} catch (Exception e) {
			running = false;
		}
		Assume.assumeTrue("SAPRFCProxyServer is not running at " + PROXY_HOST + ":" + PROXY_PORT + ", start it with start-testmode.sh", running);
	}

	@Test
	public void testJobCompiles() {
		assertTrue(SapJob.class.isAssignableFrom(jobClass));
	}

	@Test
	public void testReadTable() throws Exception {
		assumeProxyServerRunning();
		SapJob job = (SapJob) jobClass.getDeclaredConstructor().newInstance();
		List<Object[]> rows = job.run();
		assertTrue("no rows read", rows.size() > 0);
		List<String> materials = new ArrayList<>();
		for (Object[] row : rows) {
			assertEquals("100", row[0]);
			assertEquals("E", row[2]);
			materials.add(row[1] + "=" + row[3]);
		}
		assertTrue(materials.toString(), materials.contains("000000000000000101=Bicycle standard"));
		assertEquals(rows.size(), job.getGlobalMap().get("tSAPRFCTableInput_1_NB_LINE"));
	}

}
