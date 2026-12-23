package org.nodel.jyhost;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public class JyHostIntegrationTest {

    @Test
    public void scriptLoadsAndEventsFlow() throws Exception {
        Path root = Files.createTempDirectory("nodel-jyhost-it-");
        Path nodesRoot = root.resolve("nodes");
        Path emitterRoot = nodesRoot.resolve("Emitter");
        Path receiverRoot = nodesRoot.resolve("Receiver");
        Files.createDirectories(emitterRoot);
        Files.createDirectories(receiverRoot);

        writeFile(emitterRoot.resolve("helper.py"),
                "def greeting():\n" +
                "    return \"hello-from-helper\"\n");

        writeFile(emitterRoot.resolve("script.py"), emitterScript(""));

        writeFile(receiverRoot.resolve("script.py"),
                "from nodetoolkit import *\n" +
                "\n" +
                "def remote_event_Message(arg):\n" +
                "    console.info(\"Receiver Message %s\" % arg)\n" +
                "\n" +
                "def remote_event_Tick():\n" +
                "    console.info(\"Receiver Tick\")\n");

        writeFile(receiverRoot.resolve("nodeConfig.json"),
                "{\n" +
                "  \"remoteBindingValues\": {\n" +
                "    \"actions\": {},\n" +
                "    \"events\": {\n" +
                "      \"Message\": {\"node\": \"Emitter\", \"event\": \"Message\"},\n" +
                "      \"Tick\": {\"node\": \"Emitter\", \"event\": \"Tick\"}\n" +
                "    }\n" +
                "  },\n" +
                "  \"paramValues\": {}\n" +
                "}\n");

        Process process = startHost(root, nodesRoot);
        StringBuilder output = new StringBuilder();
        Thread gobbler = startGobbler(process.getInputStream(), output);

        try {
            int port = waitForPort(root.resolve(".lastHTTPPort"), process, output, 30000);
            String baseUrl = "http://127.0.0.1:" + port;

            waitForContains(baseUrl + "/REST/nodes", "\"Emitter\"", process, output, 30000);
            waitForContains(baseUrl + "/REST/nodes", "\"Receiver\"", process, output, 30000);
            waitForContains(baseUrl + "/REST/nodes/Emitter/actions", "\"NoArg\"", process, output, 30000);
            waitForContains(baseUrl + "/REST/nodes/Emitter/actions", "\"Emit\"", process, output, 30000);

            httpGet(baseUrl + "/REST/nodes/Emitter/actions/NoArg/call");
            httpGet(baseUrl + "/REST/nodes/Emitter/actions/Emit/call?arg=hello");

            waitForContains(baseUrl + "/REST/nodes/Receiver/console?from=0&max=200", "Receiver Tick", process, output, 30000);
            waitForContains(baseUrl + "/REST/nodes/Receiver/console?from=0&max=200", "Receiver Message hello", process, output, 30000);

            // lifecycle: @before_main, 'main' (proving the local 'helper' module import) and @after_main
            String emitterConsole = baseUrl + "/REST/nodes/Emitter/console?from=0&max=200";
            waitForContains(emitterConsole, "Emitter before_main ran", process, output, 30000);
            waitForContains(emitterConsole, "Emitter main ran hello-from-helper", process, output, 30000);
            waitForContains(emitterConsole, "Emitter after_main ran", process, output, 30000);

            // lifecycle: @at_cleanup (fires when the script change is detected and the interpreter is recycled)
            Path emitterScriptFile = emitterRoot.resolve("script.py");
            writeFile(emitterScriptFile, emitterScript("# touched to trigger a reload\n"));
            Files.setLastModifiedTime(emitterScriptFile,
                    FileTime.fromMillis(Files.getLastModifiedTime(emitterScriptFile).toMillis() + 10000));
            waitForContains(emitterConsole, "Emitter at_cleanup ran", process, output, 60000);
        } finally {
            stopHost(process, gobbler);
            deleteTree(root);
        }
    }

    /**
     * Device protocols compare what they receive with byte literals and hex-encode it for logging. Both have to
     * work for bytes of 0x80 and above, directly from a socket and by way of a request queue.
     */
    @Test
    public void binaryDeviceDataMatchesByteLiterals() throws Exception {
        Path root = Files.createTempDirectory("nodel-jyhost-it-");
        Path nodesRoot = root.resolve("nodes");
        Path displayRoot = nodesRoot.resolve("Display");
        Files.createDirectories(displayRoot);

        try (ServerSocket tcpDevice = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
             DatagramSocket udpDevice = new DatagramSocket(0, InetAddress.getLoopbackAddress())) {
            startDaemon(() -> serveDisplay(tcpDevice));
            startDaemon(() -> echo(udpDevice));

            writeFile(displayRoot.resolve("script.py"), displayScript(tcpDevice.getLocalPort(), udpDevice.getLocalPort()));

            Process process = startHost(root, nodesRoot);
            StringBuilder output = new StringBuilder();
            Thread gobbler = startGobbler(process.getInputStream(), output);

            try {
                int port = waitForPort(root.resolve(".lastHTTPPort"), process, output, 30000);
                String console = "http://127.0.0.1:" + port + "/REST/nodes/Display/console?from=0&max=200";

                waitForContains(console, "UDP matched aa0180ff", process, output, 30000);
                waitForContains(console, "TCP negotiated fffd18", process, output, 30000);
                waitForContains(console, "Queue acknowledged aaff01034112257b", process, output, 30000);
            } finally {
                stopHost(process, gobbler);
                deleteTree(root);
            }
        }
    }

    /**
     * Jython discards the compiled standard library if its JAR timestamps, which carry no time zone, look older than
     * the compiled files do. East of the UK that meant every node compiled the library from source on every start.
     * Reading the library from its JAR also keeps a listing of the whole JAR in memory.
     */
    @Test
    public void standardLibraryLoadsPrecompiledInAnyTimeZone() throws Exception {
        Path root = Files.createTempDirectory("nodel-jyhost-it-");
        Path nodesRoot = root.resolve("nodes");
        Path nodeRoot = nodesRoot.resolve("Importer");
        Files.createDirectories(nodeRoot);
        writeFile(nodeRoot.resolve("script.py"),
                "import threading, zipimport\n" +
                "console.info('Loaded from %s, JAR listings kept: %d' % (\n" +
                "    threading.__file__.split('/')[-1], len(zipimport._zip_directory_cache)))\n");

        Process process = startHost(root, nodesRoot, "-Duser.timezone=Australia/Melbourne");
        StringBuilder output = new StringBuilder();
        Thread gobbler = startGobbler(process.getInputStream(), output);

        try {
            int port = waitForPort(root.resolve(".lastHTTPPort"), process, output, 30000);
            waitForContains("http://127.0.0.1:" + port + "/REST/nodes/Importer/console?from=0&max=200",
                    "Loaded from threading$py.class, JAR listings kept: 0", process, output, 30000);
        } finally {
            stopHost(process, gobbler);
            deleteTree(root);
        }
    }

    /**
     * Compiled scripts are kept between starts, which must never bring back an old script or fail because of a bad file.
     */
    @Test
    public void restartRunsTheCurrentScript() throws Exception {
        Path root = Files.createTempDirectory("nodel-jyhost-it-");
        Path nodesRoot = root.resolve("nodes");
        Path script = nodesRoot.resolve("Cached").resolve("script.py");
        Path compiled = nodesRoot.resolve("Cached").resolve(".nodel").resolve("script.py.compiled");
        Files.createDirectories(script.getParent());

        try {
            writeFile(script, "console.info('version %s' % 1)\n");
            assertNodeLogs(root, nodesRoot, "Cached", "version 1");
            assertTrue(Files.exists(compiled), "The compiled script should have been kept");

            // unchanged
            assertNodeLogs(root, nodesRoot, "Cached", "version 1");

            // changed while the host wasn't running
            writeFile(script, "console.info('version %s' % 2)\n");
            assertNodeLogs(root, nodesRoot, "Cached", "version 2");

            // damaged, e.g. by a power failure
            byte[] content = Files.readAllBytes(compiled);
            Files.write(compiled, Arrays.copyOf(content, content.length / 2));
            assertNodeLogs(root, nodesRoot, "Cached", "version 2");
        } finally {
            deleteTree(root);
        }
    }

    /**
     * What Jython 2.7 changed and recipes written for 2.5 depend on.
     */
    @Test
    public void recipesWrittenForJython25StillWork() throws Exception {
        Path root = Files.createTempDirectory("nodel-jyhost-it-");
        Path nodesRoot = root.resolve("nodes");
        Path recipeRoot = nodesRoot.resolve("Recip\u00e9"); // (file names with accents need care; node names ignore them)
        Files.createDirectories(recipeRoot);

        try {
            writeFile(recipeRoot.resolve("script.py"), recipeFor25());
            // (dates only go wrong away from UTC)
            assertNodeLogs(root, nodesRoot, "Recipe", "Differences: none.", "-Duser.timezone=Australia/Melbourne");
        } finally {
            deleteTree(root);
        }
    }

    private static String recipeFor25() {
        return "import os, java, datetime, time\n" +
                "\n" +
                "differences = []\n" +
                "\n" +
                "def check(name, func):\n" +
                "    try:\n" +
                "        if not func(): differences.append(name)\n" +
                "    except Exception, e:\n" +
                "        differences.append('%s (%s)' % (name, e))\n" +
                "\n" +
                "info = json_decode('{\"id\": \"\\\\u00aa\\\\u0001\", \"numbers\": [5, 6, 7], \"names\": [\"a\", \"b\"]}')\n" +
                "id = info['id']\n" +
                "\n" +
                "def forget(key):\n" +
                "    del info[key]\n" +
                "    return True\n" +
                "\n" +
                "check('missing key', lambda: info['label'] is None and (info['label'] or 'none') == 'none')\n" +
                "check('missing key in a format', lambda: '%(label)s' % info == 'None')\n" +
                "check('deleting a missing key', lambda: forget('label'))\n" +
                "check('printed map', lambda: str(json_decode('{\"a\": {\"b\": 1}}')) == '{a={b=1}}')\n" +
                "check('remove by index', lambda: info['numbers'].remove(1) == 6 and list(info['numbers']) == [5, 7])\n" +
                "check('remove by value', lambda: info['names'].remove('a') and not info['names'].remove('z'))\n" +
                "check('Java collection of values', lambda: json_decode('{\"a\": 1}').values().size() == 1)\n" +
                "check('text equal to bytes', lambda: id == '\\xaa\\x01' and id[0] == chr(0xaa))\n" +
                "check('text and bytes joined', lambda: '\\xff' + id == '\\xff\\xaa\\x01')\n" +
                "check('text as a dictionary key', lambda: {'\\xaa\\x01': 1}[id] == 1)\n" +
                "check('text searched for bytes', lambda: id.startswith('\\xaa') and '\\x01' in id)\n" +
                "check('text as hex', lambda: id.encode('hex') == 'aa01')\n" +
                "\n" +
                "def write(name):\n" +
                "    f = open(name, 'w')\n" +
                "    f.write('x')\n" +
                "    f.close()\n" +
                "    return True\n" +
                "\n" +
                "check('folder with an accent', lambda: os.getcwd().endswith('Recip\\xe9'))\n" +
                "check('file in that folder', lambda: os.path.exists(os.path.join(os.getcwd(), 'script.py')))\n" +
                "check('that folder in Java', lambda: java.io.File(os.getcwd(), 'script.py').exists())\n" +
                "check('file name with an accent', lambda: write('caf\\xe9.txt') and os.path.getsize('caf\\xe9.txt') == 1)\n" +
                "check('that file in a listing', lambda: 'caf\\xe9.txt' in os.listdir('.'))\n" +
                "check('that file removed', lambda: os.remove('caf\\xe9.txt') is None and not os.path.exists('caf\\xe9.txt'))\n" +
                "check('blank folder name', lambda: os.path.exists('') and 'script.py' in os.listdir(''))\n" +
                "check('script name', lambda: __name__ != '__main__')\n" +
                "\n" +
                "check('map compared with nothing', lambda: (info > None) != (info < None))\n" +
                "check('Java set compared with nothing', lambda: info.keySet() != None and {info.keySet(): 1})\n" +
                "check('undecodable text as hex', lambda: json_decode('{\"a\": \"\\\\ufffdJ\"}')['a'].encode('hex') == 'fd4a')\n" +
                "check('date given to Java', lambda: ' 03:04:05' in json_encode({'at': datetime.datetime(2020, 1, 2, 3, 4, 5)}))\n" +
                "check('time followed by text', lambda: time.strptime('03:04:05.678Z', '%H:%M:%S')[3:6] == (3, 4, 5))\n" +
                "check('time without a year', lambda: time.strptime('14:30', '%H:%M')[0] == 1970)\n" +
                "check('formatted time with an accent', lambda: time.strftime('%Hh\\xe9', (2020, 1, 2, 3, 4, 5, 3, 2, 0)) == '03h\\xe9')\n" +
                "\n" +
                "console.info('Differences: %s.' % (', '.join(differences) or 'none'))\n";
    }

    private static void assertNodeLogs(Path root, Path nodesRoot, String node, String expected, String... jvmArgs) throws Exception {
        Files.deleteIfExists(root.resolve(".lastHTTPPort"));
        Process process = startHost(root, nodesRoot, jvmArgs);
        StringBuilder output = new StringBuilder();
        Thread gobbler = startGobbler(process.getInputStream(), output);

        try {
            int port = waitForPort(root.resolve(".lastHTTPPort"), process, output, 30000);
            waitForContains("http://127.0.0.1:" + port + "/REST/nodes/" + node + "/console?from=0&max=200",
                    expected, process, output, 30000);
        } finally {
            stopHost(process, gobbler);
        }
    }

    private static String displayScript(int tcpPort, int udpPort) {
        return "queue = request_queue()\n" +
                "\n" +
                "def tcp_received(data):\n" +
                "    if data[0] == '\\xff' and data[1] == '\\xfd':\n" +
                "        console.info('TCP negotiated %s' % data.encode('hex'))\n" +
                "        tcp.send('\\xff\\xfc%s' % data[2])\n" +
                "        queue.request(lambda: tcp.send('\\xaa\\x12\\x01\\x01\\x25\\x39'), acknowledged)\n" +
                "    elif data.startswith('\\xaa'):\n" +
                "        queue.handle(data)\n" +
                "\n" +
                "def acknowledged(resp):\n" +
                "    if resp[0] != '\\xaa' or resp[1] != '\\xff':\n" +
                "        raise Exception('Bad message structure')\n" +
                "    console.info('Queue acknowledged %s' % resp.encode('hex'))\n" +
                "\n" +
                "def tcp_sent(data):\n" +
                "    console.info('TCP sent %s' % data.encode('hex'))\n" +
                "\n" +
                "tcp = TCP(dest='127.0.0.1:" + tcpPort + "', received=tcp_received, sent=tcp_sent,\n" +
                "          sendDelimiters=None, receiveDelimiters=None)\n" +
                "\n" +
                "def udp_received(source, data):\n" +
                "    if data == '\\xaa\\x01\\x80\\xff':\n" +
                "        console.info('UDP matched %s' % data.encode('hex'))\n" +
                "\n" +
                "udp = UDP(source='127.0.0.1:0', dest='127.0.0.1:" + udpPort + "', received=udp_received,\n" +
                "          ready=lambda: udp.send('\\xaa\\x01\\x80\\xff'))\n";
    }

    /**
     * A display that opens with a telnet option request and only acknowledges commands once it's been refused.
     */
    private static void serveDisplay(ServerSocket server) {
        while (!server.isClosed()) {
            try (Socket socket = server.accept()) {
                socket.getOutputStream().write(new byte[] {(byte) 0xff, (byte) 0xfd, 0x18});
                byte[] refusal = socket.getInputStream().readNBytes(3);
                if (refusal.length == 3 && refusal[1] == (byte) 0xfc) {
                    socket.getInputStream().readNBytes(6);
                    socket.getOutputStream().write(
                            new byte[] {(byte) 0xaa, (byte) 0xff, 0x01, 0x03, 0x41, 0x12, 0x25, 0x7b});
                }
                socket.getInputStream().read();
            } catch (IOException ignore) {
            }
        }
    }

    private static void echo(DatagramSocket socket) {
        DatagramPacket packet = new DatagramPacket(new byte[512], 512);
        while (!socket.isClosed()) {
            try {
                socket.receive(packet);
                socket.send(packet);
            } catch (IOException ignore) {
            }
        }
    }

    private static void startDaemon(Runnable runnable) {
        Thread thread = new Thread(runnable);
        thread.setDaemon(true);
        thread.start();
    }

    private static void stopHost(Process process, Thread gobbler) throws InterruptedException {
        process.destroy();
        if (!process.waitFor(10, TimeUnit.SECONDS)) {
            process.destroyForcibly();
        }
        gobbler.join(5000);
    }

    private static String emitterScript(String suffix) {
        return "from nodetoolkit import *\n" +
                "import helper\n" +
                "\n" +
                "local_event_Message = LocalEvent(\"Message\")\n" +
                "local_event_Tick = LocalEvent(\"Tick\")\n" +
                "\n" +
                "@before_main\n" +
                "def prepare():\n" +
                "    console.info(\"Emitter before_main ran\")\n" +
                "\n" +
                "def main():\n" +
                "    console.info(\"Emitter main ran %s\" % helper.greeting())\n" +
                "\n" +
                "@after_main\n" +
                "def follow_up():\n" +
                "    console.info(\"Emitter after_main ran\")\n" +
                "\n" +
                "@at_cleanup\n" +
                "def farewell():\n" +
                "    console.info(\"Emitter at_cleanup ran\")\n" +
                "\n" +
                "def local_action_NoArg():\n" +
                "    console.info(\"Emitter NoArg called\")\n" +
                "    local_event_Tick.emit()\n" +
                "\n" +
                "def local_action_Emit(arg):\n" +
                "    console.info(\"Emitter Emit called with %s\" % arg)\n" +
                "    local_event_Message.emit(arg)\n" +
                suffix;
    }

    private static Process startHost(Path root, Path nodesRoot, String... jvmArgs) throws IOException {
        String javaExec = resolveJavaExecutable();
        String classpath = System.getProperty("java.class.path");

        List<String> command = new ArrayList<>();
        command.add(javaExec);
        command.addAll(Arrays.asList(jvmArgs));
        command.addAll(Arrays.asList(
                "-cp", classpath,
                "org.nodel.jyhost.Launch",
                "-p", "0",
                "-r", nodesRoot.toString(),
                "--disableAdvertisements"));

        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(root.toFile());
        builder.redirectErrorStream(true);
        return builder.start();
    }

    private static String resolveJavaExecutable() {
        String javaHome = System.getProperty("java.home");
        String bin = isWindows() ? "java.exe" : "java";
        Path javaPath = Paths.get(javaHome, "bin", bin);
        if (Files.isExecutable(javaPath)) {
            return javaPath.toString();
        }
        return "java";
    }

    private static boolean isWindows() {
        String os = System.getProperty("os.name");
        return os != null && os.toLowerCase().contains("win");
    }

    private static Thread startGobbler(InputStream inputStream, StringBuilder output) {
        Thread thread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    synchronized (output) {
                        if (output.length() < 20000) {
                            output.append(line).append('\n');
                        }
                    }
                }
            } catch (IOException ignore) {
            }
        });
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static int waitForPort(Path portFile, Process process, StringBuilder output, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (!process.isAlive()) {
                fail("Host process exited early.\n" + output);
            }
            if (Files.exists(portFile)) {
                String portText = new String(Files.readAllBytes(portFile), StandardCharsets.UTF_8).trim();
                if (!portText.isEmpty()) {
                    return Integer.parseInt(portText);
                }
            }
            Thread.sleep(200);
        }
        fail("Timed out waiting for host port file.\n" + output);
        return -1;
    }

    private static void waitForContains(String url, String token, Process process, StringBuilder output, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        String lastBody = null;
        while (System.currentTimeMillis() < deadline) {
            if (!process.isAlive()) {
                fail("Host process exited early.\n" + output);
            }
            try {
                lastBody = httpGet(url);
                if (lastBody.contains(token)) {
                    return;
                }
            } catch (IOException ignore) {
            }
            Thread.sleep(250);
        }
        fail("Timed out waiting for '" + token + "' in " + url + ". Last response:\n" + lastBody);
    }

    private static String httpGet(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(2000);
        connection.setReadTimeout(2000);

        int code = connection.getResponseCode();
        InputStream stream = (code >= 200 && code < 400) ? connection.getInputStream() : connection.getErrorStream();
        if (stream == null) {
            return "";
        }

        try (InputStream inputStream = stream) {
            return readAll(inputStream);
        } finally {
            connection.disconnect();
        }
    }

    private static String readAll(InputStream inputStream) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = inputStream.read(buffer)) > 0) {
            baos.write(buffer, 0, count);
        }
        return new String(baos.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void writeFile(Path path, String content) throws IOException {
        Files.write(path, content.getBytes(StandardCharsets.UTF_8));
    }

    private static void deleteTree(Path root) {
        try {
            Files.walk(root)
                    .sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ignore) {
                        }
                    });
        } catch (IOException ignore) {
        }
    }
}
