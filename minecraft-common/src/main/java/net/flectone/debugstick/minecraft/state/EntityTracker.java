package net.flectone.debugstick.minecraft.state;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerAttachEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerRemoveEntityEffect;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnLivingEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnPlayer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Mirrors client-visible entities, their metadata (e.g. TextDisplay text, custom names, sneaking/invisibility),
 * and passenger mount relationships (e.g. chat bubbles and nameplates).
 */
@NullMarked
public final class EntityTracker {

    private final Map<Integer, TrackedEntity> entities = new ConcurrentHashMap<>();
    private final Map<Integer, int[]> passengersByVehicle = new ConcurrentHashMap<>();
    private final StateWaiter waiter = new StateWaiter();

    public void clear() {
        entities.clear();
        passengersByVehicle.clear();
        waiter.notifyUpdated();
    }

    public void onSpawnEntity(WrapperPlayServerSpawnEntity packet) {
        int id = packet.getEntityId();
        UUID uuid = packet.getUUID().orElse(null);
        TrackedEntity entity = new TrackedEntity(
                id, uuid, packet.getEntityType(),
                packet.getPosition().getX(), packet.getPosition().getY(), packet.getPosition().getZ()
        );
        entities.put(id, entity);
        waiter.notifyUpdated();
    }

    public void onSpawnLivingEntity(WrapperPlayServerSpawnLivingEntity packet) {
        int id = packet.getEntityId();
        TrackedEntity entity = new TrackedEntity(
                id, packet.getEntityUUID(), packet.getEntityType(),
                packet.getPosition().getX(), packet.getPosition().getY(), packet.getPosition().getZ()
        );
        if (packet.getEntityMetadata() != null) {
            for (EntityData<?> data : packet.getEntityMetadata()) {
                entity.metadata.put(data.getIndex(), data);
            }
        }

        entities.put(id, entity);
        waiter.notifyUpdated();
    }

    public void onSpawnPlayer(WrapperPlayServerSpawnPlayer packet) {
        int id = packet.getEntityId();
        TrackedEntity entity = new TrackedEntity(
                id, packet.getUUID(), EntityTypes.PLAYER,
                packet.getPosition().getX(), packet.getPosition().getY(), packet.getPosition().getZ()
        );
        if (packet.getEntityMetadata() != null) {
            for (EntityData<?> data : packet.getEntityMetadata()) {
                entity.metadata.put(data.getIndex(), data);
            }
        }

        entities.put(id, entity);
        waiter.notifyUpdated();
    }

    public void onAttachEntity(WrapperPlayServerAttachEntity packet) {
        if (packet.isLeash()) {
            return;
        }

        int passengerId = packet.getAttachedId();
        int vehicleId = packet.getHoldingId();
        if (vehicleId < 0) {
            passengersByVehicle.entrySet().removeIf(entry -> containsId(entry.getValue(), passengerId));
        } else {
            passengersByVehicle.put(vehicleId, new int[]{passengerId});
        }

        waiter.notifyUpdated();
    }

    private static boolean containsId(int[] ids, int target) {
        for (int id : ids) {
            if (id == target) {
                return true;
            }
        }

        return false;
    }

    public void onEntityMetadata(WrapperPlayServerEntityMetadata packet) {
        TrackedEntity entity = entities.get(packet.getEntityId());
        if (entity == null) {
            return;
        }

        for (EntityData<?> data : packet.getEntityMetadata()) {
            entity.metadata.put(data.getIndex(), data);
        }

        waiter.notifyUpdated();
    }

    public void onEntityRelativeMove(WrapperPlayServerEntityRelativeMove packet) {
        TrackedEntity entity = entities.get(packet.getEntityId());
        if (entity == null) {
            return;
        }

        entity.x += packet.getDeltaX();
        entity.y += packet.getDeltaY();
        entity.z += packet.getDeltaZ();
        waiter.notifyUpdated();
    }

    public void onEntityRelativeMoveAndRotation(WrapperPlayServerEntityRelativeMoveAndRotation packet) {
        TrackedEntity entity = entities.get(packet.getEntityId());
        if (entity == null) {
            return;
        }

        entity.x += packet.getDeltaX();
        entity.y += packet.getDeltaY();
        entity.z += packet.getDeltaZ();
        waiter.notifyUpdated();
    }

    public void onEntityTeleport(WrapperPlayServerEntityTeleport packet) {
        TrackedEntity entity = entities.get(packet.getEntityId());
        if (entity == null) {
            return;
        }

        entity.x = packet.getPosition().getX();
        entity.y = packet.getPosition().getY();
        entity.z = packet.getPosition().getZ();
        waiter.notifyUpdated();
    }

    public void onEntityEquipment(WrapperPlayServerEntityEquipment packet) {
        TrackedEntity entity = entities.get(packet.getEntityId());
        if (entity == null || packet.getEquipment() == null) {
            return;
        }

        for (Equipment equipment : packet.getEquipment()) {
            if (equipment.getSlot() != null && equipment.getItem() != null) {
                entity.equipment.put(equipment.getSlot(), equipment.getItem());
            }
        }

        waiter.notifyUpdated();
    }

    public void onEntityEffect(WrapperPlayServerEntityEffect packet) {
        TrackedEntity entity = entities.get(packet.getEntityId());
        if (entity == null || packet.getPotionType() == null) {
            return;
        }

        entity.effects.put(packet.getPotionType().getName().toString(), packet.getEffectAmplifier());
        waiter.notifyUpdated();
    }

    public void onRemoveEntityEffect(WrapperPlayServerRemoveEntityEffect packet) {
        TrackedEntity entity = entities.get(packet.getEntityId());
        if (entity == null || packet.getPotionType() == null) {
            return;
        }

        entity.effects.remove(packet.getPotionType().getName().toString());
        waiter.notifyUpdated();
    }

    public void onSetPassengers(WrapperPlayServerSetPassengers packet) {
        int vehicleId = packet.getEntityId();
        int[] passengers = packet.getPassengers();

        if (passengers.length == 0) {
            passengersByVehicle.remove(vehicleId);
        } else {
            passengersByVehicle.put(vehicleId, passengers.clone());
        }

        waiter.notifyUpdated();
    }

    public void onDestroyEntities(WrapperPlayServerDestroyEntities packet) {
        for (int entityId : packet.getEntityIds()) {
            entities.remove(entityId);
            passengersByVehicle.remove(entityId);
        }

        waiter.notifyUpdated();
    }

    public @Nullable TrackedEntity byId(int entityId) {
        return entities.get(entityId);
    }

    public List<TrackedEntity> all() {
        return List.copyOf(entities.values());
    }

    public List<TrackedEntity> byType(EntityType type) {
        return entities.values().stream()
                .filter(entity -> entity.type().equals(type))
                .toList();
    }

    public List<TrackedEntity> passengersOf(int vehicleEntityId) {
        int[] ids = passengersByVehicle.get(vehicleEntityId);
        if (ids == null || ids.length == 0) {
            return List.of();
        }

        List<TrackedEntity> result = new ArrayList<>();
        for (int passengerId : ids) {
            TrackedEntity passenger = entities.get(passengerId);
            if (passenger != null) {
                result.add(passenger);
            }
        }

        return List.copyOf(result);
    }

    public TrackedEntity awaitEntity(Predicate<TrackedEntity> predicate, Duration timeout, String description) {
        return waiter.awaitNonNull(
                () -> entities.values().stream().filter(predicate).findFirst().orElse(null),
                timeout,
                description
        );
    }

    public TrackedEntity awaitPassengerOf(
            int vehicleEntityId,
            Predicate<TrackedEntity> predicate,
            Duration timeout,
            String description
    ) {
        return waiter.awaitNonNull(
                () -> passengersOf(vehicleEntityId).stream().filter(predicate).findFirst().orElse(null),
                timeout,
                "passenger of entity #" + vehicleEntityId + " matching " + description
        );
    }

    public void awaitDestroyed(int entityId, Duration timeout) {
        waiter.awaitNonNull(
                () -> entities.containsKey(entityId) ? null : Boolean.TRUE,
                timeout,
                "entity #" + entityId + " to be destroyed"
        );
    }

    @NullMarked
    public static final class TrackedEntity {

        private final int entityId;
        private final @Nullable UUID uniqueId;
        private final EntityType type;
        private volatile double x;
        private volatile double y;
        private volatile double z;
        private final Map<Integer, EntityData<?>> metadata = new ConcurrentHashMap<>();
        private final Map<EquipmentSlot, ItemStack> equipment = new ConcurrentHashMap<>();
        private final Map<String, Integer> effects = new ConcurrentHashMap<>();

        private TrackedEntity(
                int entityId,
                @Nullable UUID uniqueId,
                EntityType type,
                double x,
                double y,
                double z
        ) {
            this.entityId = entityId;
            this.uniqueId = uniqueId;
            this.type = type;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public int entityId() {
            return entityId;
        }

        public @Nullable UUID uniqueId() {
            return uniqueId;
        }

        public EntityType type() {
            return type;
        }

        public double x() {
            return x;
        }

        public double y() {
            return y;
        }

        public double z() {
            return z;
        }

        public Map<Integer, EntityData<?>> metadata() {
            return Map.copyOf(metadata);
        }

        public @Nullable EntityData<?> metadataAt(int index) {
            return metadata.get(index);
        }

        public Map<EquipmentSlot, ItemStack> equipment() {
            return Map.copyOf(equipment);
        }

        public @Nullable ItemStack equipmentIn(EquipmentSlot slot) {
            return equipment.get(slot);
        }

        public Map<String, Integer> activeEffects() {
            return Map.copyOf(effects);
        }

        public boolean hasEffect(String potionNameContains) {
            return effects.keySet().stream().anyMatch(key -> key.contains(potionNameContains));
        }

        /**
         * Inspects all component/optional-component/string metadata entries for a plain-text substring
         * (works seamlessly across version-specific TextDisplay and CustomName metadata indices).
         */
        public boolean containsMetadataText(String substring) {
            PlainTextComponentSerializer serializer = PlainTextComponentSerializer.plainText();
            for (EntityData<?> data : metadata.values()) {
                Object value = data.getValue();
                if (value instanceof Component component && serializer.serialize(component).contains(substring)) {
                    return true;
                }

                if (value instanceof Optional<?> optional && optional.isPresent()
                        && optional.get() instanceof Component component
                        && serializer.serialize(component).contains(substring)) {
                    return true;
                }

                if (value instanceof String text && text.contains(substring)) {
                    return true;
                }
            }

            return false;
        }

    }

}
