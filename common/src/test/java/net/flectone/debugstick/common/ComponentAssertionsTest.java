package net.flectone.debugstick.common;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.regex.Pattern;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

class ComponentAssertionsTest {

    @Test
    void verifiesNestedColorsHoverClickInsertionFontAndTranslations() {
        Component rich = Component.text("[Chat] ", NamedTextColor.GRAY)
                .append(Component.text("Alice", TextColor.fromHexString("#FF55AA"))
                        .decorate(TextDecoration.BOLD)
                        .insertion("@Alice")
                        .font(Key.key("minecraft", "uniform"))
                        .hoverEvent(HoverEvent.showText(Component.text("Click to whisper Alice")))
                        .clickEvent(ClickEvent.suggestCommand("/msg Alice ")))
                .append(Component.text(": "))
                .append(Component.translatable("chat.type.text", Component.text("Hello world!")));

        ComponentAssertions.assertThat(rich)
                .containsPlain("Alice")
                .matchesPlain(Pattern.compile("\\[Chat] Alice"))
                .hasColor(NamedTextColor.GRAY)
                .hasHexColor("#FF55AA")
                .hasDecoration(TextDecoration.BOLD)
                .hasHoverText("Click to whisper Alice")
                .hasClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/msg Alice ")
                .hasClickEventContaining(ClickEvent.Action.SUGGEST_COMMAND, "Alice")
                .hasInsertion("@Alice")
                .hasFont("uniform")
                .hasTranslationKey("chat.type.text");
    }

    @Test
    void verifiesHoverItemAndHoverEntityAndDiagnosticFailures() {
        Component itemHover = Component.text("[Diamond Sword]")
                .hoverEvent(HoverEvent.showItem(Key.key("minecraft", "diamond_sword"), 1));
        ComponentAssertions.assertThat(itemHover).hasHoverItem("diamond_sword");

        Component entityHover = Component.text("[Creeper]")
                .hoverEvent(HoverEvent.showEntity(Key.key("minecraft", "creeper"), UUID.randomUUID()));
        ComponentAssertions.assertThat(entityHover).hasHoverEntity("creeper");

        AssertionError failure = assertThrows(
                AssertionError.class,
                () -> ComponentAssertions.assertThat(itemHover).hasHexColor("#123456")
        );
        assertTrue(failure.getMessage().contains("Actual plain"));
        assertTrue(failure.getMessage().contains("Actual JSON"));
    }

}
