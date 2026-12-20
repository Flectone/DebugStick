package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTimeUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateHealth;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Mirrors client-visible block updates, world time, and player health/food state.
 */
@NullMarked
public final class WorldState {

    private final Map<Vector3i, BlockSnapshot> updatedBlocks = new ConcurrentHashMap<>();
    private final StateWaiter waiter = new StateWaiter();

    private volatile long worldAge;
    private volatile long timeOfDay;
    private volatile float health = 20.0f;
    private volatile int food = 20;
    private volatile float saturation = 5.0f;

    public void onBlockChange(WrapperPlayServerBlockChange packet) {
        Vector3i position = packet.getBlockPosition();
        WrappedBlockState blockState = packet.getBlockState();
        String typeName = blockState != null && blockState.getType() != null
                ? blockState.getType().getName()
                : "id:" + packet.getBlockId();
        updatedBlocks.put(position, new BlockSnapshot(position, packet.getBlockId(), typeName));
        waiter.notifyUpdated();
    }

    public void onTimeUpdate(WrapperPlayServerTimeUpdate packet) {
        this.worldAge = packet.getWorldAge();
        this.timeOfDay = packet.getTimeOfDay();
        waiter.notifyUpdated();
    }

    public void onUpdateHealth(WrapperPlayServerUpdateHealth packet) {
        this.health = packet.getHealth();
        this.food = packet.getFood();
        this.saturation = packet.getFoodSaturation();
        waiter.notifyUpdated();
    }

    public @Nullable BlockSnapshot blockAt(int x, int y, int z) {
        return updatedBlocks.get(new Vector3i(x, y, z));
    }

    public BlockSnapshot awaitBlock(int x, int y, int z, Predicate<BlockSnapshot> predicate, Duration timeout) {
        Vector3i pos = new Vector3i(x, y, z);
        return waiter.awaitNonNull(
                () -> {
                    BlockSnapshot snapshot = updatedBlocks.get(pos);
                    return snapshot != null && predicate.test(snapshot) ? snapshot : null;
                },
                timeout,
                "BlockChange at (" + x + ", " + y + ", " + z + ") (current=" + updatedBlocks.get(pos) + ")"
        );
    }

    public long worldAge() {
        return worldAge;
    }

    public long timeOfDay() {
        return timeOfDay;
    }

    public float health() {
        return health;
    }

    public int food() {
        return food;
    }

    public float saturation() {
        return saturation;
    }

    public void awaitHealth(Predicate<Float> predicate, Duration timeout) {
        waiter.awaitNonNull(
                () -> predicate.test(health) ? Boolean.TRUE : null,
                timeout,
                "Health matching predicate (current=" + health + ")"
        );
    }

    @NullMarked
    public record BlockSnapshot(Vector3i position, int blockStateId, String blockTypeName) {
    }

}
