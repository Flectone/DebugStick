package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerClearTitles;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetTitleSubtitle;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetTitleText;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetTitleTimes;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTitle;
import java.time.Duration;
import java.util.function.Predicate;
import net.flectone.debugstick.common.ComponentAssertions;
import net.kyori.adventure.text.Component;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Mirrors client-visible title, subtitle, and timing state across Minecraft 1.8.8 through latest.
 */
@NullMarked
public final class TitleState {

    private final StateWaiter waiter = new StateWaiter();

    private volatile @Nullable Component title;
    private volatile @Nullable Component subtitle;
    private volatile int fadeInTicks = 10;
    private volatile int stayTicks = 70;
    private volatile int fadeOutTicks = 20;

    public void onTitleText(WrapperPlayServerSetTitleText packet) {
        this.title = packet.getTitle();
        waiter.notifyUpdated();
    }

    public void onSubtitle(WrapperPlayServerSetTitleSubtitle packet) {
        this.subtitle = packet.getSubtitle();
        waiter.notifyUpdated();
    }

    public void onTitleTimes(WrapperPlayServerSetTitleTimes packet) {
        this.fadeInTicks = packet.getFadeInTicks();
        this.stayTicks = packet.getStayTicks();
        this.fadeOutTicks = packet.getFadeOutTicks();
        waiter.notifyUpdated();
    }

    public void onClearTitles(WrapperPlayServerClearTitles packet) {
        this.title = null;
        this.subtitle = null;
        if (packet.getReset()) {
            this.fadeInTicks = 10;
            this.stayTicks = 70;
            this.fadeOutTicks = 20;
        }

        waiter.notifyUpdated();
    }

    public void onLegacyTitle(WrapperPlayServerTitle packet) {
        WrapperPlayServerTitle.TitleAction action = packet.getAction();
        if (action == null) {
            return;
        }

        switch (action) {
            case SET_TITLE -> this.title = packet.getTitle();
            case SET_SUBTITLE -> this.subtitle = packet.getSubtitle();
            case SET_TIMES_AND_DISPLAY -> {
                this.fadeInTicks = packet.getFadeInTicks();
                this.stayTicks = packet.getStayTicks();
                this.fadeOutTicks = packet.getFadeOutTicks();
            }
            case HIDE -> {
                this.title = null;
                this.subtitle = null;
            }
            case RESET -> {
                this.title = null;
                this.subtitle = null;
                this.fadeInTicks = 10;
                this.stayTicks = 70;
                this.fadeOutTicks = 20;
            }
            default -> {
            }
        }

        waiter.notifyUpdated();
    }

    public Snapshot current() {
        return new Snapshot(title, subtitle, fadeInTicks, stayTicks, fadeOutTicks);
    }

    public Snapshot awaitTitle(Predicate<Snapshot> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> {
                    Snapshot snapshot = current();
                    return predicate.test(snapshot) ? snapshot : null;
                },
                timeout,
                "TitleState matching predicate (current=" + current() + ")"
        );
    }

    public Snapshot awaitTitleContaining(String substring, Duration timeout) {
        return awaitTitle(snapshot -> snapshot.titlePlain().contains(substring), timeout);
    }

    @NullMarked
    public record Snapshot(
            @Nullable Component title,
            @Nullable Component subtitle,
            int fadeInTicks,
            int stayTicks,
            int fadeOutTicks
    ) {

        public String titlePlain() {
            return title != null ? ComponentAssertions.plainText(title) : "";
        }

        public String subtitlePlain() {
            return subtitle != null ? ComponentAssertions.plainText(subtitle) : "";
        }

    }

}
