package net.flectone.debugstick.common.bridge;

import java.nio.file.Path;
import java.util.Map;
import org.jspecify.annotations.NullMarked;

/**
 * Shared HTTP JSON-RPC protocol constants and parameter validation helpers between the test runner
 * and server bridge agents.
 */
@NullMarked
public final class BridgeProtocol {

    public static final String PROPERTY_PORT = "debugstick.bridge.port";
    public static final String PROPERTY_TOKEN = "debugstick.bridge.token";
    public static final String HEADER_TOKEN = "X-DebugStick-Token";

    public static final String PATH_HEALTH = "/api/health";
    public static final String PATH_ACTION = "/api/action";

    public static final String ACTION_SERVER_INFO = "server_info";
    public static final String ACTION_CONSOLE_COMMAND = "console_command";
    public static final String ACTION_GRANT_PERMISSION = "grant_permission";
    public static final String ACTION_REVOKE_PERMISSION = "revoke_permission";
    public static final String ACTION_HAS_PERMISSION = "has_permission";
    public static final String ACTION_SET_OPERATOR = "set_operator";
    public static final String ACTION_TELEPORT_PLAYER = "teleport_player";
    public static final String ACTION_GIVE_MAIN_HAND_ITEM = "give_main_hand_item";
    public static final String ACTION_SET_GAMEMODE = "set_gamemode";
    public static final String ACTION_APPLY_POTION_EFFECT = "apply_potion_effect";
    public static final String ACTION_CLEAR_POTION_EFFECTS = "clear_potion_effects";
    public static final String ACTION_KILL_PLAYER = "kill_player";
    public static final String ACTION_TRIGGER_SIGN_CHANGE = "trigger_sign_change";
    public static final String ACTION_READ_SERVER_FILE = "read_server_file";
    public static final String ACTION_WRITE_SERVER_FILE = "write_server_file";
    public static final String ACTION_POLL_PACKETS = "poll_packets";

    private BridgeProtocol() {
    }

    public static Path resolveSafeServerPath(Path serverRoot, String relativePath) {
        Path normalizedRoot = serverRoot.toAbsolutePath().normalize();
        Path resolved = normalizedRoot.resolve(relativePath).normalize();
        if (!resolved.startsWith(normalizedRoot)) {
            throw new IllegalArgumentException("Path escapes server directory: " + relativePath);
        }

        return resolved;
    }

    public static String requireString(Map<String, Object> parameters, String key) {
        Object value = parameters.get(key);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new IllegalArgumentException("Missing required string parameter: " + key);
        }

        return text;
    }

    public static String requireStringAllowEmpty(Map<String, Object> parameters, String key) {
        Object value = parameters.get(key);
        if (!(value instanceof String text)) {
            throw new IllegalArgumentException("Missing required string parameter: " + key);
        }

        return text;
    }

}
