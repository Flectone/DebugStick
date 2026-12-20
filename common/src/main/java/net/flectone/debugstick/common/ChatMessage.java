package net.flectone.debugstick.common;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Decoded chat or actionbar message received by a {@link TestClient}.
 */
@NullMarked
public record ChatMessage(
        Component component,
        String plainText,
        @Nullable String senderPlain,
        boolean overlay
) {

    public static ChatMessage of(Component component, boolean overlay) {
        return of(component, null, overlay);
    }

    public static ChatMessage of(Component component, @Nullable Component sender, boolean overlay) {
        PlainTextComponentSerializer serializer = PlainTextComponentSerializer.plainText();
        String plain = serializer.serialize(component);
        String senderName = sender != null ? serializer.serialize(sender) : null;
        return new ChatMessage(component, plain, senderName, overlay);
    }

}
