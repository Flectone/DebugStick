package net.flectone.debugstick.common.bridge;

import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Bridge action request payload (regular class rather than a record so legacy Gson versions bundled
 * in Minecraft 1.8.8–1.19.4 servers can deserialize it cleanly).
 */
@NullMarked
public final class BridgeRequest {

    private @Nullable String action;
    private @Nullable Map<String, Object> parameters;

    @SuppressWarnings("unused")
    private BridgeRequest() {
    }

    public BridgeRequest(String action, Map<String, Object> parameters) {
        this.action = action;
        this.parameters = parameters;
    }

    public @Nullable String action() {
        return action;
    }

    public @Nullable Map<String, Object> parameters() {
        return parameters;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }

        if (!(other instanceof BridgeRequest that)) {
            return false;
        }

        return Objects.equals(action, that.action) && Objects.equals(parameters, that.parameters);
    }

    @Override
    public int hashCode() {
        return Objects.hash(action, parameters);
    }

    @Override
    public String toString() {
        return "BridgeRequest[action=" + action + ", parameters=" + parameters + "]";
    }

}
