package net.flectone.debugstick.common;

import java.util.UUID;
import org.jspecify.annotations.NullMarked;

/**
 * Platform-agnostic simulated client connected to a {@link TestServer}.
 */
@NullMarked
public interface TestClient extends AutoCloseable {

    String username();

    UUID uniqueId();

    boolean isConnected();

    long mark();

    PacketRecorder recorder();

    void sendChat(String message);

    void sendCommand(String command);

    default ChatExpectation expectChat() {
        return new ChatExpectation(recorder()).chatOnly();
    }

    default ChatExpectation expectActionBar() {
        return new ChatExpectation(recorder()).overlayOnly();
    }

    void disconnect();

    @Override
    default void close() {
        disconnect();
    }

}
