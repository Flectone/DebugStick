package net.flectone.debugstick.common.bridge;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("BridgeProtocol")
class BridgeProtocolTest {

    @Test
    @DisplayName("should resolve nested relative paths inside server root")
    void shouldResolveNestedRelativePathsInsideServerRoot(@TempDir Path serverRoot) {
        // given / when
        Path resolved = BridgeProtocol.resolveSafeServerPath(serverRoot, "plugins/flectonepulse/config.yml");

        // then
        assertEquals(serverRoot.resolve("plugins").resolve("flectonepulse").resolve("config.yml").normalize(), resolved);
    }

    @Test
    @DisplayName("should reject path traversal attempts escaping server root")
    void shouldRejectPathTraversalEscapingServerRoot(@TempDir Path serverRoot) {
        // given / when / then
        assertThrows(IllegalArgumentException.class, () ->
                BridgeProtocol.resolveSafeServerPath(serverRoot, "../secret.toml")
        );
        assertThrows(IllegalArgumentException.class, () ->
                BridgeProtocol.resolveSafeServerPath(serverRoot, "plugins/../../outside.yml")
        );
    }

    @Test
    @DisplayName("should reject missing blank or non-string required parameters instead of coercing to null")
    void shouldValidateRequiredStringParameters() {
        // given
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("valid", "flectonepulse reload");
        parameters.put("blank", "   ");
        parameters.put("empty", "");
        parameters.put("number", 42);
        parameters.put("nullValue", null);

        // when / then
        assertEquals("flectonepulse reload", BridgeProtocol.requireString(parameters, "valid"));
        assertThrows(IllegalArgumentException.class, () -> BridgeProtocol.requireString(parameters, "missing"));
        assertThrows(IllegalArgumentException.class, () -> BridgeProtocol.requireString(parameters, "nullValue"));
        assertThrows(IllegalArgumentException.class, () -> BridgeProtocol.requireString(parameters, "blank"));
        assertThrows(IllegalArgumentException.class, () -> BridgeProtocol.requireString(parameters, "number"));

        assertEquals("", BridgeProtocol.requireStringAllowEmpty(parameters, "empty"));
        assertThrows(IllegalArgumentException.class, () -> BridgeProtocol.requireStringAllowEmpty(parameters, "nullValue"));
        assertThrows(IllegalArgumentException.class, () -> BridgeProtocol.requireStringAllowEmpty(parameters, "number"));
    }

}
