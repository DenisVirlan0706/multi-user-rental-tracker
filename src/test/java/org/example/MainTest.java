package org.example;

import infrastructure.Database;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import repository.sqlite.SqliteUserRepository;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.function.IntConsumer;

import static org.junit.jupiter.api.Assertions.*;

class MainTest {

    @TempDir
    Path dir;

    @Test
    void runWiresTheLayersAndStoresDataInTheDatabaseFile() {
        String path = dir.resolve("test.db").toString();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();

        int code = Main.run(path, input("2", "denis", "secret123", "5"), print(out), print(err));

        assertEquals(0, code);
        assertTrue(text(out).contains("Goodbye!"));
        assertEquals("", text(err));
        try (Database reopened = new Database(path)) {
            SqliteUserRepository stored = new SqliteUserRepository(reopened);
            assertEquals("denis", stored.findFirst().orElseThrow().username());
            assertTrue(stored.findPasswordHash("denis").isPresent());
        }
    }

    @Test
    void runReportsUnopenableDatabaseWithExitCodeOne() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();

        int code = Main.run(dir.toString(), input("5"), print(out), print(err)); // a folder is not a database file

        assertEquals(1, code);
        assertTrue(text(err).startsWith("Error: Cannot"));
        assertFalse(text(err).contains(dir.toString()));
        assertEquals("", text(out));
    }

    @Test
    void pathFromUsesFirstArgumentOrDefault() {
        assertEquals("custom.db", Main.pathFrom(new String[]{"custom.db"}, null));
        assertEquals("app.db", Main.pathFrom(new String[0], null));
    }

    @Test
    void mainRunsOnStandardStreamsAndPassesExitCodeToHandler() {
        String path = dir.resolve("main.db").toString();
        InputStream originalIn = System.in;
        PrintStream originalOut = System.out;
        IntConsumer originalExit = Main.exitHandler;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int[] exitCode = {-1};
        try {
            System.setIn(input("3"));   // Exit de pe ecranul de autentificare
            System.setOut(print(out));
            Main.exitHandler = code -> exitCode[0] = code;

            Main.main(new String[]{path});
        } finally {
            System.setIn(originalIn);
            System.setOut(originalOut);
            Main.exitHandler = originalExit;
        }

        assertEquals(0, exitCode[0]);
        assertTrue(text(out).contains("Goodbye!"));
    }
    @Test
    void pathFromUsesEnvironmentValueWhenNoArgument() {
        String[] args = new String[0];
        String envValue = "/data/app.db";

        assertEquals("/data/app.db", Main.pathFrom(args, envValue));
    }
    @Test
    void runReportsUnexpectedErrorWithExitCodeOne() {
        String path = dir.resolve("unexpected.db").toString();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();

        int code = Main.run(path, null, print(out), print(err)); // null input makes ConsoleApp fail after the database opened

        assertEquals(1, code);
        assertEquals("Error: The application could not continue.", text(err).trim());
        assertEquals("", text(out));
    }
    @Test
    void pathFromPrefersArgumentOverEnvironmentValue() {
        String[] args = new String[]{"custom.db"};
        String envValue = "/data/env.db";

        assertEquals("custom.db", Main.pathFrom(args, envValue));
    }

    @Test
    void pathFromUsesDefaultWhenEnvironmentValueIsEmpty() {
        String[] args = new String[0];

        assertEquals(Main.DEFAULT_DB_PATH, Main.pathFrom(args, ""));
    }

    @Test
    void pathFromUsesDefaultWhenEnvironmentValueIsBlank() {
        String[] args = new String[0];

        assertEquals(Main.DEFAULT_DB_PATH, Main.pathFrom(args, "   "));
    }

    // ---------- helpers ----------

    private static InputStream input(String... lines) {
        return new ByteArrayInputStream((String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
    }

    private static PrintStream print(ByteArrayOutputStream bytes) {
        return new PrintStream(bytes, true, StandardCharsets.UTF_8);
    }

    private static String text(ByteArrayOutputStream bytes) {
        return bytes.toString(StandardCharsets.UTF_8);
    }
}
