package net.flectone.debugstick.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

class PacketRecorderTest {

    @Test
    void awaitsAsyncMatchingChatAfterMark() {
        PacketRecorder recorder = new PacketRecorder("Bob");
        recorder.recordPacket(
                PacketDirection.INBOUND, "PLAY", 0x01, "SYSTEM_CHAT_MESSAGE", 10,
                "old", ChatMessage.of(Component.text("Old message"), false)
        );

        long mark = recorder.mark();
        CompletableFuture.runAsync(() -> {
            try {
                Thread.sleep(60);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }

            recorder.recordPacket(
                    PacketDirection.INBOUND, "PLAY", 0x01, "SYSTEM_CHAT_MESSAGE", 15,
                    "new", ChatMessage.of(Component.text("Hello async!"), Component.text("Alice"), false)
            );
        });

        ChatMessage matched = new ChatExpectation(recorder)
                .since(mark)
                .fromSender("Alice")
                .containsPlain("Hello async!")
                .within(Duration.ofSeconds(2));

        assertEquals("Hello async!", matched.plainText());
        assertEquals("Alice", matched.senderPlain());
    }

    @Test
    void failsCleanlyWhenExpectedPacketDoesNotArrive() {
        PacketRecorder recorder = new PacketRecorder("Bob");
        assertThrows(AssertionError.class, () -> new ChatExpectation(recorder)
                .containsPlain("never arrives")
                .within(Duration.ofMillis(100)));
    }

}
