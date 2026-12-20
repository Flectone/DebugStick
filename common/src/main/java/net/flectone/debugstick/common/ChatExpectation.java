package net.flectone.debugstick.common;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Fluent asynchronous expectation for incoming chat or actionbar messages.
 */
@NullMarked
public final class ChatExpectation {

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(5);

    private final PacketRecorder recorder;
    private long afterSequence = 0;
    private @Nullable Boolean expectedOverlay;
    private final List<Predicate<ChatMessage>> predicates = new ArrayList<>();
    private final List<String> descriptions = new ArrayList<>();

    public ChatExpectation(PacketRecorder recorder) {
        this.recorder = Objects.requireNonNull(recorder, "recorder");
    }

    public ChatExpectation since(long sequence) {
        this.afterSequence = sequence;
        return this;
    }

    public ChatExpectation overlayOnly() {
        this.expectedOverlay = true;
        descriptions.add("overlay=true (actionbar)");
        return this;
    }

    public ChatExpectation chatOnly() {
        this.expectedOverlay = false;
        descriptions.add("overlay=false (chat)");
        return this;
    }

    public ChatExpectation containsPlain(String substring) {
        predicates.add(message -> message.plainText().contains(substring));
        descriptions.add("plain contains \"" + substring + "\"");
        return this;
    }

    public ChatExpectation equalsPlain(String exactText) {
        predicates.add(message -> message.plainText().equals(exactText));
        descriptions.add("plain equals \"" + exactText + "\"");
        return this;
    }

    public ChatExpectation matchesPlain(String regex) {
        return matchesPlain(Pattern.compile(regex));
    }

    public ChatExpectation matchesPlain(Pattern pattern) {
        predicates.add(message -> ComponentAssertions.matchesPlain(message.component(), pattern));
        descriptions.add("plain matches /" + pattern + "/");
        return this;
    }

    public ChatExpectation hasColor(TextColor color) {
        predicates.add(message -> ComponentAssertions.hasColor(message.component(), color));
        descriptions.add("color=" + color.asHexString());
        return this;
    }

    public ChatExpectation hasHexColor(String hex) {
        predicates.add(message -> ComponentAssertions.hasHexColor(message.component(), hex));
        descriptions.add("color=" + hex);
        return this;
    }

    public ChatExpectation hasDecoration(TextDecoration decoration) {
        return hasDecoration(decoration, TextDecoration.State.TRUE);
    }

    public ChatExpectation hasDecoration(TextDecoration decoration, TextDecoration.State state) {
        predicates.add(message -> ComponentAssertions.hasDecoration(message.component(), decoration, state));
        descriptions.add("decoration " + decoration + "=" + state);
        return this;
    }

    public ChatExpectation hasHoverText(String substring) {
        predicates.add(message -> ComponentAssertions.hasHoverText(message.component(), substring));
        descriptions.add("hover contains \"" + substring + "\"");
        return this;
    }

    public ChatExpectation hasHoverItem(String itemKeyContains) {
        predicates.add(message -> ComponentAssertions.hasHoverItem(message.component(), itemKeyContains));
        descriptions.add("hoverItem contains \"" + itemKeyContains + "\"");
        return this;
    }

    public ChatExpectation hasHoverEntity(String entityTypeContains) {
        predicates.add(message -> ComponentAssertions.hasHoverEntity(message.component(), entityTypeContains));
        descriptions.add("hoverEntity contains \"" + entityTypeContains + "\"");
        return this;
    }

    public ChatExpectation hasClickEvent(ClickEvent.Action<?> action, String exactValue) {
        predicates.add(message -> ComponentAssertions.hasClickEvent(message.component(), action, exactValue));
        descriptions.add("click " + action + "=\"" + exactValue + "\"");
        return this;
    }

    public ChatExpectation hasClickEventContaining(ClickEvent.Action<?> action, String substring) {
        predicates.add(message -> ComponentAssertions.hasClickEventContaining(message.component(), action, substring));
        descriptions.add("click " + action + " contains \"" + substring + "\"");
        return this;
    }

    public ChatExpectation hasInsertion(String insertion) {
        predicates.add(message -> ComponentAssertions.hasInsertion(message.component(), insertion));
        descriptions.add("insertion=\"" + insertion + "\"");
        return this;
    }

    public ChatExpectation hasTranslationKey(String translationKey) {
        predicates.add(message -> ComponentAssertions.hasTranslationKey(message.component(), translationKey));
        descriptions.add("translationKey=\"" + translationKey + "\"");
        return this;
    }

    public ChatExpectation hasFont(String fontKey) {
        predicates.add(message -> ComponentAssertions.hasFont(message.component(), fontKey));
        descriptions.add("font=\"" + fontKey + "\"");
        return this;
    }

    public ChatExpectation fromSender(String expectedSender) {
        predicates.add(message -> expectedSender.equals(message.senderPlain()) || message.plainText().contains(expectedSender));
        descriptions.add("sender is \"" + expectedSender + "\"");
        return this;
    }

    public ChatExpectation matchingComponent(Predicate<Component> predicate, String description) {
        predicates.add(message -> predicate.test(message.component()));
        descriptions.add(description);
        return this;
    }

    public ChatMessage within(Duration timeout) {
        RecordedPacket packet = recorder.awaitPacket(afterSequence, this::matchesPacket, timeout, buildDescription());
        return (ChatMessage) Objects.requireNonNull(packet.payload());
    }

    public ChatMessage await() {
        return within(DEFAULT_TIMEOUT);
    }

    public void assertAbsentFor(Duration duration) {
        recorder.awaitNoPacket(afterSequence, this::matchesPacket, duration, buildDescription());
    }

    private boolean matchesPacket(RecordedPacket packet) {
        if (packet.direction() != PacketDirection.INBOUND) {
            return false;
        }

        if (!(packet.payload() instanceof ChatMessage message)) {
            return false;
        }

        if (expectedOverlay != null && message.overlay() != expectedOverlay) {
            return false;
        }

        for (Predicate<ChatMessage> predicate : predicates) {
            if (!predicate.test(message)) {
                return false;
            }
        }

        return true;
    }

    private String buildDescription() {
        if (descriptions.isEmpty()) {
            return "any chat message";
        }

        return "chat message where " + String.join(" AND ", descriptions);
    }

}
