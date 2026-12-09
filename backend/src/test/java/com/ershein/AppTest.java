package com.ershein;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class AppTest {

    @Test
    void oldDatabaseIsRenamedWithItsJournal() throws Exception {
        Path dir = Files.createTempDirectory("ershein-db");
        Files.writeString(dir.resolve("ershak-v3.db"), "data");
        Files.writeString(dir.resolve("ershak-v3.db-wal"), "wal");

        App.keepOldDatabase("jdbc:sqlite:" + dir.resolve("ershein-v3.db"));

        assertEquals("data", Files.readString(dir.resolve("ershein-v3.db")));
        assertEquals("wal", Files.readString(dir.resolve("ershein-v3.db-wal")));
        assertFalse(Files.exists(dir.resolve("ershak-v3.db")));
    }

    @Test
    void existingNewDatabaseIsLeftAlone() throws Exception {
        Path dir = Files.createTempDirectory("ershein-db");
        Files.writeString(dir.resolve("ershein.db"), "new");
        Files.writeString(dir.resolve("ershak.db"), "old");

        App.keepOldDatabase("jdbc:sqlite:" + dir.resolve("ershein.db"));

        assertEquals("new", Files.readString(dir.resolve("ershein.db")));
        assertTrue(Files.exists(dir.resolve("ershak.db")));
    }
}
