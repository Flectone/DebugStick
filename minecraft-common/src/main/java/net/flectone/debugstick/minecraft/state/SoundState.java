package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.protocol.sound.Sound;
import com.github.retrooper.packetevents.protocol.sound.SoundCategory;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntitySoundEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSoundEffect;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Records sound effects played to the client across {@code SOUND_EFFECT}, {@code ENTITY_SOUND_EFFECT},
 * and legacy {@code NAMED_SOUND_EFFECT}.
 */
@NullMarked
public final class SoundState {

    private final List<PlayedSound> sounds = new CopyOnWriteArrayList<>();
    private final StateWaiter waiter = new StateWaiter();

    public void onSoundEffect(WrapperPlayServerSoundEffect packet) {
        Sound sound = packet.getSound();
        String name = sound != null ? sound.getSoundId().toString() : "id:" + packet.getSoundId();
        sounds.add(new PlayedSound(name, packet.getSoundCategory(), packet.getVolume(), packet.getPitch(), -1));
        waiter.notifyUpdated();
    }

    public void onEntitySoundEffect(WrapperPlayServerEntitySoundEffect packet) {
        Sound sound = packet.getSound();
        String name = sound != null ? sound.getSoundId().toString() : "id:" + packet.getSoundId();
        sounds.add(new PlayedSound(name, packet.getSoundCategory(), packet.getVolume(), packet.getPitch(), packet.getEntityId()));
        waiter.notifyUpdated();
    }

    public int mark() {
        return sounds.size();
    }

    public List<PlayedSound> all() {
        return List.copyOf(sounds);
    }

    public List<PlayedSound> since(int mark) {
        List<PlayedSound> snapshot = List.copyOf(sounds);
        if (mark >= snapshot.size()) {
            return List.of();
        }

        return snapshot.subList(Math.max(0, mark), snapshot.size());
    }

    public PlayedSound awaitSound(String nameContains, Duration timeout) {
        return awaitSoundSince(0, sound -> sound.soundName().contains(nameContains), timeout, "sound containing \"" + nameContains + "\"");
    }

    public PlayedSound awaitSoundSince(int mark, Predicate<PlayedSound> predicate, Duration timeout, String description) {
        return waiter.awaitNonNull(
                () -> since(mark).stream().filter(predicate).findFirst().orElse(null),
                timeout,
                description
        );
    }

    @NullMarked
    public record PlayedSound(
            String soundName,
            @Nullable SoundCategory category,
            float volume,
            float pitch,
            int entityId
    ) {
    }

}
