package me.nedayazady.globalstafflogger.manager;

import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SpyManager {

    private static final Pattern TOGGLE_ENTRY = Pattern.compile(
            "\\{\\s*\"uuid\"\\s*:\\s*\"([0-9a-fA-F-]{36})\"\\s*,\\s*"
                    + "\"chat\"\\s*:\\s*(true|false)\\s*,\\s*"
                    + "\"cmd\"\\s*:\\s*(true|false)\\s*,\\s*"
                    + "\"switch\"\\s*:\\s*(true|false)\\s*}");

    private final Path togglesFile;
    private final Logger logger;
    private final Set<UUID> chatSpyEnabled = new HashSet<>();
    private final Set<UUID> cmdSpyEnabled = new HashSet<>();
    private final Set<UUID> switchSpyEnabled = new HashSet<>();

    public SpyManager(Path togglesFile, Logger logger) {
        this.togglesFile = togglesFile;
        this.logger = logger;
        loadToggles();
    }

    public synchronized boolean isChatSpyEnabled(UUID uuid) {
        return chatSpyEnabled.contains(uuid);
    }

    public synchronized void toggleChatSpy(UUID uuid) {
        if (chatSpyEnabled.contains(uuid)) {
            chatSpyEnabled.remove(uuid);
        } else {
            chatSpyEnabled.add(uuid);
        }
        saveToggles();
    }

    public synchronized boolean isCmdSpyEnabled(UUID uuid) {
        return cmdSpyEnabled.contains(uuid);
    }

    public synchronized void toggleCmdSpy(UUID uuid) {
        if (cmdSpyEnabled.contains(uuid)) {
            cmdSpyEnabled.remove(uuid);
        } else {
            cmdSpyEnabled.add(uuid);
        }
        saveToggles();
    }

    public synchronized boolean isSwitchSpyEnabled(UUID uuid) {
        return switchSpyEnabled.contains(uuid);
    }

    public synchronized void toggleSwitchSpy(UUID uuid) {
        if (switchSpyEnabled.contains(uuid)) {
            switchSpyEnabled.remove(uuid);
        } else {
            switchSpyEnabled.add(uuid);
        }
        saveToggles();
    }

    public synchronized void retainPermittedToggles(UUID uuid, boolean chatAllowed, boolean cmdAllowed,
                                                     boolean switchAllowed) {
        boolean changed = false;
        changed |= !chatAllowed && chatSpyEnabled.remove(uuid);
        changed |= !cmdAllowed && cmdSpyEnabled.remove(uuid);
        changed |= !switchAllowed && switchSpyEnabled.remove(uuid);
        if (changed) {
            saveToggles();
        }
    }

    private void loadToggles() {
        if (!Files.exists(togglesFile)) {
            return;
        }

        try {
            String json = Files.readString(togglesFile);
            Map<UUID, ToggleState> loaded = parseToggles(json);
            for (Map.Entry<UUID, ToggleState> entry : loaded.entrySet()) {
                UUID uuid = entry.getKey();
                ToggleState state = entry.getValue();
                if (state.chat) {
                    chatSpyEnabled.add(uuid);
                }
                if (state.cmd) {
                    cmdSpyEnabled.add(uuid);
                }
                if (state.switchSpy) {
                    switchSpyEnabled.add(uuid);
                }
            }
        } catch (IOException | IllegalArgumentException exception) {
            logger.error("Failed to load spy toggles from {}.", togglesFile, exception);
        }
    }

    private Map<UUID, ToggleState> parseToggles(String json) {
        Map<UUID, ToggleState> loaded = new HashMap<>();
        int index = skipWhitespace(json, 0);
        if (index >= json.length() || json.charAt(index++) != '[') {
            throw new IllegalArgumentException("Expected a JSON array.");
        }

        index = skipWhitespace(json, index);
        if (index < json.length() && json.charAt(index) == ']') {
            ensureEnd(json, index + 1);
            return loaded;
        }

        while (index < json.length()) {
            Matcher matcher = TOGGLE_ENTRY.matcher(json);
            matcher.region(index, json.length());
            if (!matcher.lookingAt()) {
                throw new IllegalArgumentException("Invalid spy toggle entry at character " + index + ".");
            }

            UUID uuid = UUID.fromString(matcher.group(1));
            loaded.put(uuid, new ToggleState(
                    Boolean.parseBoolean(matcher.group(2)),
                    Boolean.parseBoolean(matcher.group(3)),
                    Boolean.parseBoolean(matcher.group(4))));

            index = skipWhitespace(json, matcher.end());
            if (index >= json.length()) {
                throw new IllegalArgumentException("Unexpected end of spy toggles JSON.");
            }
            char delimiter = json.charAt(index++);
            if (delimiter == ']') {
                ensureEnd(json, index);
                return loaded;
            }
            if (delimiter != ',') {
                throw new IllegalArgumentException("Expected ',' or ']' at character " + (index - 1) + ".");
            }
            index = skipWhitespace(json, index);
        }

        throw new IllegalArgumentException("Unterminated spy toggles JSON.");
    }

    private int skipWhitespace(String value, int index) {
        while (index < value.length() && Character.isWhitespace(value.charAt(index))) {
            index++;
        }
        return index;
    }

    private void ensureEnd(String value, int index) {
        if (skipWhitespace(value, index) != value.length()) {
            throw new IllegalArgumentException("Unexpected content after spy toggles JSON.");
        }
    }

    private void saveToggles() {
        Set<UUID> playerIds = new HashSet<>();
        playerIds.addAll(chatSpyEnabled);
        playerIds.addAll(cmdSpyEnabled);
        playerIds.addAll(switchSpyEnabled);

        StringBuilder json = new StringBuilder("[\n");
        boolean first = true;
        for (UUID uuid : playerIds) {
            if (!first) {
                json.append(",\n");
            }
            json.append("  {\"uuid\":\"").append(uuid)
                    .append("\",\"chat\":").append(chatSpyEnabled.contains(uuid))
                    .append(",\"cmd\":").append(cmdSpyEnabled.contains(uuid))
                    .append(",\"switch\":").append(switchSpyEnabled.contains(uuid))
                    .append('}');
            first = false;
        }
        json.append("\n]\n");

        Path temporaryFile = togglesFile.resolveSibling(togglesFile.getFileName() + ".tmp");
        try {
            Files.createDirectories(togglesFile.getParent());
            Files.writeString(temporaryFile, json);
            try {
                Files.move(temporaryFile, togglesFile, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporaryFile, togglesFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            logger.error("Failed to save spy toggles to {}.", togglesFile, exception);
        }
    }

    private static final class ToggleState {
        private final boolean chat;
        private final boolean cmd;
        private final boolean switchSpy;

        private ToggleState(boolean chat, boolean cmd, boolean switchSpy) {
            this.chat = chat;
            this.cmd = cmd;
            this.switchSpy = switchSpy;
        }
    }
}
