package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCloseWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerOpenWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Mirrors the client's open container/packet GUI inventory state ({@code OPEN_WINDOW}, {@code WINDOW_ITEMS}, {@code SET_SLOT}).
 */
@NullMarked
public final class InventoryState {

    private final StateWaiter waiter = new StateWaiter();
    private volatile @Nullable MutableInventory openInventory;

    public void onOpenWindow(WrapperPlayServerOpenWindow packet) {
        this.openInventory = new MutableInventory(packet.getContainerId(), packet.getTitle());
        waiter.notifyUpdated();
    }

    public void onWindowItems(WrapperPlayServerWindowItems packet) {
        MutableInventory current = openInventory;
        if (current == null || current.containerId != packet.getWindowId()) {
            return;
        }

        List<ItemStack> items = packet.getItems();
        for (int index = 0; index < items.size(); index++) {
            current.slots.put(index, items.get(index));
        }

        waiter.notifyUpdated();
    }

    public void onSetSlot(WrapperPlayServerSetSlot packet) {
        MutableInventory current = openInventory;
        if (current == null || current.containerId != packet.getWindowId()) {
            return;
        }

        current.slots.put(packet.getSlot(), packet.getItem());
        waiter.notifyUpdated();
    }

    public void onCloseWindow(WrapperPlayServerCloseWindow packet) {
        MutableInventory current = openInventory;
        if (current != null && (packet.getWindowId() == 0 || current.containerId == packet.getWindowId())) {
            openInventory = null;
            waiter.notifyUpdated();
        }
    }

    public @Nullable OpenInventory current() {
        MutableInventory current = openInventory;
        return current != null ? current.snapshot() : null;
    }

    public OpenInventory awaitOpen(Duration timeout) {
        return awaitOpen(ignored -> true, timeout);
    }

    public OpenInventory awaitOpen(Predicate<OpenInventory> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> {
                    OpenInventory snapshot = current();
                    return snapshot != null && predicate.test(snapshot) ? snapshot : null;
                },
                timeout,
                "open inventory matching predicate"
        );
    }

    public ItemStack awaitSlot(int slotIndex, Predicate<ItemStack> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> {
                    OpenInventory snapshot = current();
                    if (snapshot == null) {
                        return null;
                    }

                    ItemStack item = snapshot.slot(slotIndex);
                    return item != null && predicate.test(item) ? item : null;
                },
                timeout,
                "inventory slot #" + slotIndex
        );
    }

    public void awaitClosed(Duration timeout) {
        waiter.awaitNonNull(() -> openInventory == null ? Boolean.TRUE : null, timeout, "inventory closed");
    }

    @NullMarked
    public record OpenInventory(int containerId, Component title, Map<Integer, ItemStack> slots) {

        public String titlePlain() {
            return PlainTextComponentSerializer.plainText().serialize(title);
        }

        public @Nullable ItemStack slot(int index) {
            return slots.get(index);
        }

    }

    private static final class MutableInventory {

        private final int containerId;
        private final Component title;
        private final Map<Integer, ItemStack> slots = new ConcurrentHashMap<>();

        private MutableInventory(int containerId, Component title) {
            this.containerId = containerId;
            this.title = title;
        }

        private OpenInventory snapshot() {
            return new OpenInventory(containerId, title, Map.copyOf(slots));
        }

    }

}
