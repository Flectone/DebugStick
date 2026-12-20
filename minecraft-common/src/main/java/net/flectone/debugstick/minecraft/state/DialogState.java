package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.protocol.dialog.Dialog;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerShowDialog;
import java.time.Duration;
import java.util.function.Predicate;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Mirrors Minecraft 1.21.6+ server dialogs ({@code SHOW_DIALOG} / {@code CLEAR_DIALOG}).
 */
@NullMarked
public final class DialogState {

    private final StateWaiter waiter = new StateWaiter();

    private volatile @Nullable Dialog currentDialog;

    public void onShowDialog(WrapperPlayServerShowDialog packet) {
        this.currentDialog = packet.getDialog();
        waiter.notifyUpdated();
    }

    public void onClearDialog() {
        this.currentDialog = null;
        waiter.notifyUpdated();
    }

    public @Nullable Dialog current() {
        return currentDialog;
    }

    public boolean isOpen() {
        return currentDialog != null;
    }

    public Dialog awaitOpen(Predicate<Dialog> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> {
                    Dialog dialog = currentDialog;
                    return dialog != null && predicate.test(dialog) ? dialog : null;
                },
                timeout,
                "Dialog matching predicate"
        );
    }

    public void awaitCleared(Duration timeout) {
        waiter.awaitNonNull(
                () -> currentDialog == null ? Boolean.TRUE : null,
                timeout,
                "Dialog to be cleared"
        );
    }

}
