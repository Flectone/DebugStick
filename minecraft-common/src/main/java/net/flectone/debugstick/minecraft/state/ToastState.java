package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.protocol.advancements.AdvancementDisplay;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementHolder;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementType;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAdvancements;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.flectone.debugstick.common.ComponentAssertions;
import net.kyori.adventure.text.Component;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Mirrors advancement toast popups received via {@code UPDATE_ADVANCEMENTS}.
 */
@NullMarked
public final class ToastState {

    private final List<TrackedToast> toasts = new CopyOnWriteArrayList<>();
    private final StateWaiter waiter = new StateWaiter();

    public void onUpdateAdvancements(WrapperPlayServerUpdateAdvancements packet) {
        if (packet.getAddedAdvancements() == null) {
            return;
        }

        for (AdvancementHolder holder : packet.getAddedAdvancements()) {
            if (holder.getAdvancement() == null || holder.getAdvancement().getDisplay() == null) {
                continue;
            }

            AdvancementDisplay display = holder.getAdvancement().getDisplay();
            toasts.add(new TrackedToast(
                    holder.getIdentifier().toString(),
                    display.getTitle(),
                    display.getDescription(),
                    display.getType(),
                    display.getIcon(),
                    display.isShowToast()
            ));
        }

        waiter.notifyUpdated();
    }

    public int mark() {
        return toasts.size();
    }

    public List<TrackedToast> all() {
        return List.copyOf(toasts);
    }

    public List<TrackedToast> since(int mark) {
        List<TrackedToast> snapshot = List.copyOf(toasts);
        if (mark >= snapshot.size()) {
            return List.of();
        }

        return snapshot.subList(Math.max(0, mark), snapshot.size());
    }

    public TrackedToast awaitToast(String titleContains, Duration timeout) {
        return awaitToastSince(0, toast -> toast.titlePlain().contains(titleContains), timeout);
    }

    public TrackedToast awaitToastSince(int mark, Predicate<TrackedToast> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> since(mark).stream().filter(predicate).findFirst().orElse(null),
                timeout,
                "Toast matching predicate"
        );
    }

    @NullMarked
    public record TrackedToast(
            String identifier,
            Component title,
            Component description,
            @Nullable AdvancementType type,
            @Nullable ItemStack icon,
            boolean showToast
    ) {

        public String titlePlain() {
            return ComponentAssertions.plainText(title);
        }

        public String descriptionPlain() {
            return ComponentAssertions.plainText(description);
        }

    }

}
