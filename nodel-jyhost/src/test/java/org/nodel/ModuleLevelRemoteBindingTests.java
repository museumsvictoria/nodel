package org.nodel;

import org.junit.jupiter.api.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Remote actions and events created at the top level of a script, rather than in 'main'.
 * These are created while the script is still loading, which used to abort a node's first load.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class ModuleLevelRemoteBindingTests extends TestBase {

    private static final String PRODUCER = "Module Level Producer";
    private static final String CONSUMER = "Module Level Consumer";

    // asks the producer for a ping using a remote action and receives it using remote events
    private static final String CONSUMER_SCRIPT =
        "def handlePing(arg):\n" +
        "    console.info('Function got %s' % arg)\n\n" +
        "create_remote_event('FunctionPing', handlePing, {'title': 'Function ping'})\n\n" +
        "@remote_event({'title': 'Decorated ping'})\n" +
        "def DecoratedPing(arg):\n" +
        "    console.info('Decorated got %s' % arg)\n\n" +
        "# clashes with the first one\n" +
        "def remote_event_FunctionPing(arg):\n" +
        "    console.info('Declared got %s' % arg)\n\n" +
        "requestPing = create_remote_action('RequestPing', {'title': 'Request ping'})\n\n" +
        "@local_action({'title': 'Request', 'schema': {'type': 'string'}})\n" +
        "def request(arg):\n" +
        "    requestPing.call(arg)\n\n" +
        "def main():\n" +
        "    console.info('Consumer node started')\n";

    private static final String CONSUMER_CONFIG =
        "{\"remoteBindingValues\": {" +
        "\"actions\": {\"RequestPing\": {\"node\": \"" + PRODUCER + "\", \"action\": \"sendPing\"}}," +
        "\"events\": {\"FunctionPing\": {\"node\": \"" + PRODUCER + "\", \"event\": \"Ping\"}," +
        " \"DecoratedPing\": {\"node\": \"" + PRODUCER + "\", \"event\": \"Ping\"}}}}";

    @BeforeAll
    public static void setup() throws IOException {
        initBrowser();
        assertTrue(createTestNode(PRODUCER, Scripts.PRODUCER), "Producer must start");

        // moved into place complete, so the first load has saved bindings like it does after a host restart
        Path staging = Files.createDirectories(resolveTempDir().resolve(CONSUMER));
        Files.writeString(staging.resolve("script.py"), CONSUMER_SCRIPT);
        Files.writeString(staging.resolve("nodeConfig.json"), CONSUMER_CONFIG);
        Files.move(staging, resolveTempDir().resolve("nodes").resolve(CONSUMER));
        assertTrue(waitForConsoleContains(CONSUMER, "Consumer node started", 30000),
            "Consumer must reach 'main' on its first load");
    }

    @AfterAll
    public static void teardown() {
        deleteTestNode(CONSUMER);
        deleteTestNode(PRODUCER);
        closeBrowser();
    }

    @Test
    @Order(1)
    public void testWorkOnFirstLoad() {
        assertPingArrives("first");
        assertListedInBindingEditor();
    }

    @Test
    @Order(2)
    public void testWorkAfterReload() {
        // saving the bindings reloads the script
        String unchanged = apiGet("/nodes/" + encode(CONSUMER) + "/remote").text();
        assertEquals(200, apiPost("/nodes/" + encode(CONSUMER) + "/remote/save", unchanged).status(),
            "Saving the bindings should succeed");

        assertPingArrives("second");
        assertListedInBindingEditor();
        assertFalse(apiGet("/nodes/" + encode(CONSUMER) + "/console?from=0&max=100").text().contains("loaded with errors"),
            "Script should load without errors");
    }

    @Test
    @Order(3)
    public void testDeclarationWithSameNameIsSkipped() {
        String console = apiGet("/nodes/" + encode(CONSUMER) + "/console?from=0&max=100").text();
        assertTrue(console.contains("'remote_event_FunctionPing' was skipped"), "Clash should be reported: " + console);
        assertFalse(console.contains("Declared got"), "Only the first of the two should receive events: " + console);
    }

    /**
     * Keeps asking, because a ping sent before the bindings are wired can be lost.
     */
    private static void assertPingArrives(String value) {
        String failure = pollUntil(() -> {
            apiPost("/nodes/" + encode(CONSUMER) + "/actions/request/call", "{\"arg\": \"" + value + "\"}");
            String console = apiGet("/nodes/" + encode(CONSUMER) + "/console?from=0&max=100").text();
            return console.contains("Function got " + value) && console.contains("Decorated got " + value);
        }, 45000, 500, "both remote events to receive '" + value + "'");
        assertNull(failure, failure);
    }

    /**
     * The binding editor only shows what is in the schema.
     */
    private static void assertListedInBindingEditor() {
        String schema = apiGet("/nodes/" + encode(CONSUMER) + "/remote/schema").text();
        for (String name : new String[] { "FunctionPing", "DecoratedPing", "RequestPing" })
            assertTrue(schema.contains(name), name + " should be in the binding schema: " + schema);
    }
}
