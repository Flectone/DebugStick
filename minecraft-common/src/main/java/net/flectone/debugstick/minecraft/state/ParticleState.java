package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerParticle;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import org.jspecify.annotations.NullMarked;

/**
 * Records particle bursts received by the client.
 */
@NullMarked
public final class ParticleState {

    private final List<SpawnedParticle> particles = new CopyOnWriteArrayList<>();
    private final StateWaiter waiter = new StateWaiter();

    public void onParticle(WrapperPlayServerParticle packet) {
        String typeName = packet.getParticle() != null && packet.getParticle().getType() != null
                ? packet.getParticle().getType().getName().toString()
                : "unknown";
        particles.add(new SpawnedParticle(
                typeName,
                packet.getPosition().getX(),
                packet.getPosition().getY(),
                packet.getPosition().getZ(),
                packet.getParticleCount(),
                packet.isLongDistance()
        ));
        waiter.notifyUpdated();
    }

    public int mark() {
        return particles.size();
    }

    public List<SpawnedParticle> all() {
        return List.copyOf(particles);
    }

    public List<SpawnedParticle> since(int mark) {
        List<SpawnedParticle> snapshot = List.copyOf(particles);
        if (mark >= snapshot.size()) {
            return List.of();
        }

        return snapshot.subList(Math.max(0, mark), snapshot.size());
    }

    public SpawnedParticle awaitParticle(String typeContains, Duration timeout) {
        return awaitParticleSince(0, particle -> particle.typeName().contains(typeContains), timeout);
    }

    public SpawnedParticle awaitParticleSince(int mark, Predicate<SpawnedParticle> predicate, Duration timeout) {
        return waiter.awaitNonNull(
                () -> since(mark).stream().filter(predicate).findFirst().orElse(null),
                timeout,
                "Particle matching predicate"
        );
    }

    @NullMarked
    public record SpawnedParticle(
            String typeName,
            double x,
            double y,
            double z,
            int count,
            boolean longDistance
    ) {
    }

}
