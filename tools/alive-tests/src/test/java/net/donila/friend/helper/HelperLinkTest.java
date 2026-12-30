package net.donila.friend.helper;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

class HelperLinkTest {
    private static final String TOKEN = "ab".repeat(32);

    @TempDir
    private Path home;
    private HttpServer helper;
    private final List<String> asked = new CopyOnWriteArrayList<>();

    @BeforeEach
    void open() throws Exception {
        helper = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        helper.start();
    }

    @AfterEach
    void close() {
        helper.stop(0);
    }

    private void answers(String path, int status, byte[] body) {
        helper.createContext(path, exchange -> {
            asked.add(exchange.getRequestMethod() + " " + path + " " + exchange.getRequestHeaders().getFirst("Authorization") + " "
                + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().add("X-Sample-Rate", "44100");
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            if (body.length > 0) exchange.getResponseBody().write(body);
            exchange.close();
        });
    }

    private void answers(String path, int status, String body) {
        answers(path, status, body.getBytes(StandardCharsets.UTF_8));
    }

    private HelperLink running() throws Exception {
        Files.writeString(home.resolve("running.json"), "{\"port\":" + helper.getAddress().getPort() + ",\"token\":\"" + TOKEN + "\",\"pid\":1}");
        return new HelperLink(home);
    }

    @Test
    void withoutTheHelperNothingHappens() {
        HelperLink link = new HelperLink(home);
        assertNull(link.door());
        assertEquals(HelperLink.Health.AWAY, link.refresh().join());
        assertThrows(CompletionException.class, () -> link.listen().join());
        assertFalse(link.start());
        assertNull(new HelperLink(null).door());
    }

    @Test
    void aDamagedAddressIsNoAddress() throws Exception {
        for (String bad : new String[] {"", "{", "[]", "{\"port\":0,\"token\":\"" + TOKEN + "\"}", "{\"port\":80,\"token\":\"x\\r\\nHost: evil\"}", "{\"token\":1}"}) {
            Files.writeString(home.resolve("running.json"), bad);
            assertNull(new HelperLink(home).door(), bad);
        }
    }

    @Test
    void healthSaysWhatWorks() throws Exception {
        answers("/health", 200, "{\"ears\":true,\"voice\":true,\"brain\":false,\"provider\":\"without\"}");
        HelperLink link = running();
        assertEquals(new HelperLink.Health(true, true, false), link.refresh().join());
        assertEquals("GET /health Bearer " + TOKEN + " ", asked.get(0));
    }

    @Test
    void aStrangeProgramOnThePortIsNotTheHelper() throws Exception {
        answers("/health", 401, "");
        assertEquals(HelperLink.Health.AWAY, running().refresh().join());
    }

    @Test
    void hearsWordsAndProblems() throws Exception {
        answers("/listen/start", 204, "");
        answers("/listen/stop", 200, "{\"text\":\"Боря, пойдём\",\"lang\":\"ru\",\"problem\":null}");
        HelperLink link = running();
        link.listen().join();
        assertEquals(new HelperLink.Heard("Боря, пойдём", null), link.heard().join());
        helper.removeContext("/listen/stop");
        answers("/listen/stop", 200, "{\"text\":\"\",\"lang\":null,\"problem\":\"not_allowed\"}");
        assertEquals("not_allowed", link.heard().join().problem());
    }

    @Test
    void speaks() throws Exception {
        answers("/say", 200, new byte[] {1, 0, 2, 0});
        HelperLink.Sound sound = running().say("Мур", "ru_ru", "радость").join();
        assertEquals(44100, sound.rate());
        assertArrayEquals(new byte[] {1, 0, 2, 0}, sound.samples());
        assertTrue(asked.get(0).contains("\"text\":\"Мур\"") && asked.get(0).contains("\"mood\":\"радость\""));
    }

    @Test
    void whatCannotBePronouncedIsNoSound() throws Exception {
        answers("/say", 204, "");
        assertNull(running().say("喵", "zh_cn", "радость").join());
    }

    @Test
    void onlyAnInstalledProgramIsStarted() throws Exception {
        Files.writeString(home.resolve("installed.json"), "{\"app\":\"relative/path\"}");
        assertFalse(new HelperLink(home).start());
        Files.writeString(home.resolve("installed.json"), "{\"app\":\"" + home.resolve("gone").toString().replace("\\", "\\\\") + "\"}");
        assertFalse(new HelperLink(home).start());
        Files.writeString(home.resolve("installed.json"), "{\"app\":{}}");
        assertFalse(new HelperLink(home).start());
    }

    /** A program that writes a line every time it is started. */
    private Path installed() throws Exception {
        Path starts = home.resolve("starts");
        Path app = home.resolve("borya");
        Files.writeString(app, "#!/bin/sh\necho \"$1\" >> '" + starts + "'\n");
        assertTrue(app.toFile().setExecutable(true));
        Files.writeString(home.resolve("installed.json"), "{\"app\":\"" + app + "\"}");
        return starts;
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aHelperThatLeftOnlyItsAddressBehindIsStartedAgain() throws Exception {
        Path starts = installed();
        HelperLink link = running();
        helper.stop(0);
        assertTrue(link.wake().join());
        for (int i = 0; i < 100 && Files.notExists(starts); i++) Thread.sleep(20);
        assertEquals("--background", Files.readString(starts).strip());
        assertFalse(link.wake().join(), "it needs time to start");
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aHelperThatAnswersIsLeftAlone() throws Exception {
        installed();
        answers("/health", 200, "{\"ears\":false,\"voice\":false,\"brain\":false}");
        assertFalse(running().wake().join(), "still reading its models");
    }
}
