package org.nodel.http.impl;

/* 
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. 
 */

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.nodel.io.UnexpectedIOException;
import org.nodel.net.HTTPSimpleResponse;

import com.sun.net.httpserver.HttpServer;

class ApacheNodelHttpClientEncodingTests {

    private static final String UTF8_SAMPLE = "// \u0295\u2022\u1d25\u2022\u0294 caf\u00e9";
    private static final String LATIN1_SAMPLE = "caf\u00e9 na\u00efve";

    private static HttpServer server;
    private static String baseUrl;
    private static ApacheNodelHttpClient client;

    @BeforeAll
    static void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);

        register("/plain-no-charset", "text/plain", UTF8_SAMPLE.getBytes(StandardCharsets.UTF_8));
        register("/html-no-charset", "text/html", ("<p>" + UTF8_SAMPLE + "</p>").getBytes(StandardCharsets.UTF_8));
        register("/no-content-type", null, UTF8_SAMPLE.getBytes(StandardCharsets.UTF_8));
        register("/blank-charset", "text/plain; charset=", UTF8_SAMPLE.getBytes(StandardCharsets.UTF_8));

        register("/json-no-charset", "application/json", ("{\"msg\":\"" + UTF8_SAMPLE + "\"}").getBytes(StandardCharsets.UTF_8));
        register("/xml-no-charset", "application/xml", ("<msg>" + UTF8_SAMPLE + "</msg>").getBytes(StandardCharsets.UTF_8));

        register("/plain-iso-8859-1", "text/plain; charset=ISO-8859-1", LATIN1_SAMPLE.getBytes(StandardCharsets.ISO_8859_1));
        register("/html-quoted-windows-1252", "text/html; CHARSET=\"windows-1252\"",
                "price \u20ac10".getBytes(Charset.forName("windows-1252")));
        register("/json-explicit-iso-8859-1", "application/json; charset=ISO-8859-1",
                ("{\"msg\":\"" + LATIN1_SAMPLE + "\"}").getBytes(StandardCharsets.ISO_8859_1));
        register("/unknown-charset", "text/plain; charset=NO-SUCH-CHARSET", "hello".getBytes(StandardCharsets.UTF_8));

        server.createContext("/gzip-utf8", exchange -> {
            byte[] compressed;
            try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    GZIPOutputStream gzip = new GZIPOutputStream(baos)) {
                gzip.write(UTF8_SAMPLE.getBytes(StandardCharsets.UTF_8));
                gzip.finish();
                compressed = baos.toByteArray();
            }
            exchange.getResponseHeaders().add("Content-Type", "text/plain");
            exchange.getResponseHeaders().add("Content-Encoding", "gzip");
            exchange.sendResponseHeaders(200, compressed.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(compressed);
            }
        });

        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        client = new ApacheNodelHttpClient();
    }

    private static void register(String path, String contentType, byte[] body) {
        server.createContext(path, exchange -> {
            if (contentType != null)
                exchange.getResponseHeaders().add("Content-Type", contentType);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
    }

    @AfterAll
    static void stopServer() throws IOException {
        if (client != null)
            client.close();
        if (server != null)
            server.stop(0);
    }

    private static String getSimple(String path) {
        return client.makeSimpleRequest(baseUrl + path, "GET", null, null, null, null, null, null, 5000, 5000);
    }

    private static HTTPSimpleResponse getFull(String path) {
        return client.makeRequest(baseUrl + path, "GET", null, null, null, null, null, null, 5000, 5000);
    }

    @Test
    void nonJsonXmlWithoutCharsetFallsBackToUtf8() {
        assertEquals(UTF8_SAMPLE, getSimple("/plain-no-charset"));
        assertEquals("<p>" + UTF8_SAMPLE + "</p>", getSimple("/html-no-charset"));
        assertEquals(UTF8_SAMPLE, getSimple("/no-content-type"));
        assertEquals(UTF8_SAMPLE, getSimple("/blank-charset"));
    }

    @Test
    void jsonAndXmlWithoutCharsetContinueToUseUtf8() {
        assertEquals("{\"msg\":\"" + UTF8_SAMPLE + "\"}", getSimple("/json-no-charset"));
        assertEquals("<msg>" + UTF8_SAMPLE + "</msg>", getSimple("/xml-no-charset"));
    }

    @Test
    void explicitCharsetHeaderIsPreserved() {
        assertEquals(LATIN1_SAMPLE, getSimple("/plain-iso-8859-1"));
        assertEquals("price \u20ac10", getSimple("/html-quoted-windows-1252"));
        assertEquals("{\"msg\":\"" + LATIN1_SAMPLE + "\"}", getSimple("/json-explicit-iso-8859-1"));
    }

    @Test
    void gzipResponseWithoutCharsetDecodesAsUtf8() {
        HTTPSimpleResponse response = getFull("/gzip-utf8");
        assertEquals(200, response.statusCode);
        assertEquals(UTF8_SAMPLE, response.content);
    }

    @Test
    void unknownExplicitCharsetRaisesUnexpectedIOException() {
        assertThrows(UnexpectedIOException.class, () -> getFull("/unknown-charset"));
    }
}
