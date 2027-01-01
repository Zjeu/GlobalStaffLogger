package me.nedayazady.globalstafflogger.manager;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpyManagerTest {

    @TempDir
    Path dataDirectory;

    @Test
    void persistsSpyTogglesAcrossManagerRestarts() {
        UUID playerId = UUID.randomUUID();
        Path togglesFile = dataDirectory.resolve("toggles.json");

        SpyManager firstRun = new SpyManager(togglesFile, LoggerFactory.getLogger(SpyManagerTest.class));
        firstRun.toggleChatSpy(playerId);
        firstRun.toggleSwitchSpy(playerId);

        SpyManager afterRestart = new SpyManager(togglesFile, LoggerFactory.getLogger(SpyManagerTest.class));

        assertTrue(afterRestart.isChatSpyEnabled(playerId));
        assertFalse(afterRestart.isCmdSpyEnabled(playerId));
        assertTrue(afterRestart.isSwitchSpyEnabled(playerId));
    }

    @Test
    void clearsSavedTogglesWhenPermissionIsMissing() {
        UUID playerId = UUID.randomUUID();
        Path togglesFile = dataDirectory.resolve("toggles.json");

        SpyManager beforeLogin = new SpyManager(togglesFile, LoggerFactory.getLogger(SpyManagerTest.class));
        beforeLogin.toggleChatSpy(playerId);
        beforeLogin.toggleCmdSpy(playerId);
        beforeLogin.toggleSwitchSpy(playerId);
        beforeLogin.retainPermittedToggles(playerId, false, true, false);

        SpyManager afterRestart = new SpyManager(togglesFile, LoggerFactory.getLogger(SpyManagerTest.class));

        assertFalse(afterRestart.isChatSpyEnabled(playerId));
        assertTrue(afterRestart.isCmdSpyEnabled(playerId));
        assertFalse(afterRestart.isSwitchSpyEnabled(playerId));
    }
}
