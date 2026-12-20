package net.flectone.debugstick.common.bridge;

import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Bridge action response payload (regular class rather than a record so legacy Gson versions
 * bundled in Minecraft 1.8.8–1.19.4 servers can serialize and deserialize it cleanly).
 */
@NullMarked
public final class BridgeResponse {

    private boolean ok;
    private @Nullable String error;
    private Map<String, Object> data = Map.of();

    @SuppressWarnings("unused")
    private BridgeResponse() {
    }

    public BridgeResponse(boolean ok, @Nullable String error, Map<String, Object> data) {
        this.ok = ok;
        this.error = error;
        this.data = data != null ? data : Map.of();
    }

    public boolean ok() {
        return ok;
    }

    public @Nullable String error() {
        return error;
    }

    public Map<String, Object> data() {
        return data != null ? data : Map.of();
    }

    public static BridgeResponse success(Map<String, Object> data) {
        return new BridgeResponse(true, null, data);
    }

    public static BridgeResponse success() {
        return new BridgeResponse(true, null, Map.of());
    }

    public static BridgeResponse failure(String error) {
        return new BridgeResponse(false, error, Map.of());
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }

        if (!(other instanceof BridgeResponse that)) {
            return false;
        }

        return ok == that.ok && Objects.equals(error, that.error) && Objects.equals(data, that.data);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ok, error, data);
    }

    @Override
    public String toString() {
        return "BridgeResponse[ok=" + ok + ", error=" + error + ", data=" + data + "]";
    }

}
