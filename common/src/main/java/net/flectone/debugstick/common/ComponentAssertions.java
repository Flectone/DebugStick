package net.flectone.debugstick.common;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Rich Adventure {@link Component} inspection and fluent assertion utilities covering colors,
 * decorations, hover events, click events, insertions, fonts, and translatable keys.
 */
@NullMarked
public final class ComponentAssertions {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final GsonComponentSerializer GSON = GsonComponentSerializer.gson();

    private ComponentAssertions() {
    }

    public static Assertion assertThat(Component component) {
        return new Assertion(Objects.requireNonNull(component, "component"));
    }

    public static String plainText(Component component) {
        return PLAIN.serialize(component);
    }

    public static String toJson(Component component) {
        return GSON.serialize(component);
    }

    public static List<Component> flatten(Component root) {
        List<Component> nodes = new ArrayList<>();
        collect(root, nodes);
        return nodes;
    }

    private static void collect(Component node, List<Component> output) {
        output.add(node);
        if (node instanceof TranslatableComponent translatable) {
            for (ComponentLike arg : translatable.arguments()) {
                if (arg != null) {
                    collect(arg.asComponent(), output);
                }
            }
        }

        for (Component child : node.children()) {
            collect(child, output);
        }
    }

    public static boolean containsPlain(Component component, String substring) {
        return plainText(component).contains(substring);
    }

    public static boolean matchesPlain(Component component, Pattern pattern) {
        return pattern.matcher(plainText(component)).find();
    }

    public static boolean hasColor(Component component, TextColor expectedColor) {
        for (Component node : flatten(component)) {
            TextColor color = node.color();
            if (color != null && color.value() == expectedColor.value()) {
                return true;
            }
        }

        return false;
    }

    public static boolean hasHexColor(Component component, String hex) {
        TextColor parsed = TextColor.fromHexString(hex.startsWith("#") ? hex : "#" + hex);
        if (parsed == null) {
            throw new IllegalArgumentException("Invalid hex color: " + hex);
        }

        return hasColor(component, parsed);
    }

    public static boolean hasDecoration(Component component, TextDecoration decoration, TextDecoration.State state) {
        for (Component node : flatten(component)) {
            if (node.decoration(decoration) == state) {
                return true;
            }
        }

        return false;
    }

    public static boolean hasClickAction(Component component, ClickEvent.Action<?> action) {
        for (Component node : flatten(component)) {
            ClickEvent<?> clickEvent = node.clickEvent();
            if (clickEvent != null && clickEvent.action() == action) {
                return true;
            }
        }

        return false;
    }

    public static boolean hasClickEvent(Component component, ClickEvent.Action<?> action, String exactValue) {
        for (Component node : flatten(component)) {
            ClickEvent<?> clickEvent = node.clickEvent();
            if (clickEvent != null && clickEvent.action() == action && exactValue.equals(extractClickValue(clickEvent))) {
                return true;
            }
        }

        return false;
    }

    public static boolean hasClickEventContaining(Component component, ClickEvent.Action<?> action, String substring) {
        for (Component node : flatten(component)) {
            ClickEvent<?> clickEvent = node.clickEvent();
            if (clickEvent != null && clickEvent.action() == action) {
                String value = extractClickValue(clickEvent);
                if (value != null && value.contains(substring)) {
                    return true;
                }
            }
        }

        return false;
    }

    public static boolean hasHoverText(Component component, String substring) {
        for (Component node : flatten(component)) {
            HoverEvent<?> hoverEvent = node.hoverEvent();
            if (hoverEvent != null && hoverEvent.action() == HoverEvent.Action.SHOW_TEXT
                    && hoverEvent.value() instanceof Component hoverComponent
                    && plainText(hoverComponent).contains(substring)) {
                return true;
            }
        }

        return false;
    }

    public static boolean hasHoverItem(Component component, String itemKeyContains) {
        for (Component node : flatten(component)) {
            HoverEvent<?> hoverEvent = node.hoverEvent();
            if (hoverEvent != null && hoverEvent.action() == HoverEvent.Action.SHOW_ITEM
                    && hoverEvent.value() instanceof HoverEvent.ShowItem showItem
                    && showItem.item().asString().contains(itemKeyContains)) {
                return true;
            }
        }

        return false;
    }

    public static boolean hasHoverEntity(Component component, String entityTypeContains) {
        for (Component node : flatten(component)) {
            HoverEvent<?> hoverEvent = node.hoverEvent();
            if (hoverEvent != null && hoverEvent.action() == HoverEvent.Action.SHOW_ENTITY
                    && hoverEvent.value() instanceof HoverEvent.ShowEntity showEntity
                    && showEntity.type().asString().contains(entityTypeContains)) {
                return true;
            }
        }

        return false;
    }

    public static boolean hasInsertion(Component component, String expectedInsertion) {
        for (Component node : flatten(component)) {
            if (expectedInsertion.equals(node.insertion())) {
                return true;
            }
        }

        return false;
    }

    public static boolean hasTranslationKey(Component component, String translationKey) {
        for (Component node : flatten(component)) {
            if (node instanceof TranslatableComponent translatable && translationKey.equals(translatable.key())) {
                return true;
            }
        }

        return false;
    }

    public static boolean hasFont(Component component, String fontKey) {
        for (Component node : flatten(component)) {
            Key font = node.font();
            if (font != null && (font.asString().equals(fontKey) || font.value().equals(fontKey))) {
                return true;
            }
        }

        return false;
    }

    public static @Nullable String findClickValue(Component component, ClickEvent.Action<?> action) {
        for (Component node : flatten(component)) {
            ClickEvent<?> clickEvent = node.clickEvent();
            if (clickEvent != null && clickEvent.action() == action) {
                return extractClickValue(clickEvent);
            }
        }

        return null;
    }

    public static List<String> findAllClickValues(Component component, ClickEvent.Action<?> action) {
        List<String> values = new ArrayList<>();
        for (Component node : flatten(component)) {
            ClickEvent<?> clickEvent = node.clickEvent();
            if (clickEvent != null && clickEvent.action() == action) {
                String value = extractClickValue(clickEvent);
                if (value != null) {
                    values.add(value);
                }
            }
        }

        return values;
    }

    public static @Nullable String extractClickValue(ClickEvent<?> clickEvent) {
        ClickEvent.Payload payload = clickEvent.payload();
        if (payload instanceof ClickEvent.Payload.Text text) {
            return text.value();
        }

        if (payload instanceof ClickEvent.Payload.Int page) {
            return String.valueOf(page.integer());
        }

        if (payload instanceof ClickEvent.Payload.Custom custom) {
            return custom.key().asString();
        }

        return payload.toString();
    }

    @NullMarked
    public static final class Assertion {

        private final Component component;

        private Assertion(Component component) {
            this.component = component;
        }

        public Assertion containsPlain(String substring) {
            if (!ComponentAssertions.containsPlain(component, substring)) {
                fail("to contain plain text \"" + substring + "\"");
            }

            return this;
        }

        public Assertion equalsPlain(String expected) {
            if (!plainText(component).equals(expected)) {
                fail("to equal plain text \"" + expected + "\"");
            }

            return this;
        }

        public Assertion matchesPlain(Pattern pattern) {
            if (!ComponentAssertions.matchesPlain(component, pattern)) {
                fail("to match pattern /" + pattern + "/");
            }

            return this;
        }

        public Assertion hasColor(TextColor color) {
            if (!ComponentAssertions.hasColor(component, color)) {
                fail("to have color " + color.asHexString());
            }

            return this;
        }

        public Assertion hasHexColor(String hex) {
            if (!ComponentAssertions.hasHexColor(component, hex)) {
                fail("to have hex color " + hex);
            }

            return this;
        }

        public Assertion hasDecoration(TextDecoration decoration) {
            return hasDecoration(decoration, TextDecoration.State.TRUE);
        }

        public Assertion hasDecoration(TextDecoration decoration, TextDecoration.State state) {
            if (!ComponentAssertions.hasDecoration(component, decoration, state)) {
                fail("to have decoration " + decoration + "=" + state);
            }

            return this;
        }

        public Assertion hasClickEvent(ClickEvent.Action<?> action, String exactValue) {
            if (!ComponentAssertions.hasClickEvent(component, action, exactValue)) {
                fail("to have click event " + action + "=\"" + exactValue + "\"");
            }

            return this;
        }

        public Assertion hasClickEventContaining(ClickEvent.Action<?> action, String substring) {
            if (!ComponentAssertions.hasClickEventContaining(component, action, substring)) {
                fail("to have click event " + action + " containing \"" + substring + "\"");
            }

            return this;
        }

        public Assertion hasHoverText(String substring) {
            if (!ComponentAssertions.hasHoverText(component, substring)) {
                fail("to have hover text containing \"" + substring + "\"");
            }

            return this;
        }

        public Assertion hasHoverItem(String itemKeyContains) {
            if (!ComponentAssertions.hasHoverItem(component, itemKeyContains)) {
                fail("to have hover item containing \"" + itemKeyContains + "\"");
            }

            return this;
        }

        public Assertion hasHoverEntity(String entityTypeContains) {
            if (!ComponentAssertions.hasHoverEntity(component, entityTypeContains)) {
                fail("to have hover entity containing \"" + entityTypeContains + "\"");
            }

            return this;
        }

        public Assertion hasInsertion(String expectedInsertion) {
            if (!ComponentAssertions.hasInsertion(component, expectedInsertion)) {
                fail("to have insertion \"" + expectedInsertion + "\"");
            }

            return this;
        }

        public Assertion hasTranslationKey(String translationKey) {
            if (!ComponentAssertions.hasTranslationKey(component, translationKey)) {
                fail("to have translation key \"" + translationKey + "\"");
            }

            return this;
        }

        public Assertion hasFont(String fontKey) {
            if (!ComponentAssertions.hasFont(component, fontKey)) {
                fail("to have font \"" + fontKey + "\"");
            }

            return this;
        }

        private void fail(String expectation) {
            throw new AssertionError(
                    "Expected component " + expectation
                            + "\n  Actual plain: \"" + plainText(component) + "\""
                            + "\n  Actual JSON:  " + toJson(component)
            );
        }

    }

}
