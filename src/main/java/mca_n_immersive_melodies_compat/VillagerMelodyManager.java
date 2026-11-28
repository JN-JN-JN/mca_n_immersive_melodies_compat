package mca_n_immersive_melodies_compat;

import immersive_melodies.item.InstrumentItem;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.ai.MemoryModuleTypeMCA;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Starts and stops Immersive Melodies for MCA villagers who stay here. */
@EventBusSubscriber(
        modid = McaNImmersiveMelodiesCompatMod.MODID,
        bus = EventBusSubscriber.Bus.GAME
)
public final class VillagerMelodyManager {
    private static final ResourceLocation MELODY = ResourceLocation.fromNamespaceAndPath(
            "immersive_melodies", "melody/zelda_underworld.midi");
    private static final int IDLE_CHECK_INTERVAL = 8;
    private static final Map<VillagerEntityMCA, PlayingState> PLAYING = new HashMap<>();
    private static final Set<VillagerEntityMCA> MANUALLY_STOPPED = new HashSet<>();

    private VillagerMelodyManager() {
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide() || entity.isPassenger()) {
            return;
        }

        updateEntityAndPassengers(entity);
    }

    private static void updateEntityAndPassengers(Entity entity) {
        if (entity.isRemoved()) {
            return;
        }
        if (entity instanceof VillagerEntityMCA villager && villager.isAlive()) {
            updateVillager(villager);
        }
        // ServerLevel ticks passengers through their vehicle without posting a separate event.
        if (entity.isVehicle()) {
            for (Entity passenger : entity.getPassengers()) {
                updateEntityAndPassengers(passenger);
            }
        }
    }

    private static void updateVillager(VillagerEntityMCA villager) {
        PlayingState state = PLAYING.get(villager);
        if (state != null) {
            updatePlaying(villager, state);
            return;
        }

        // Give MCA one more tick after a player retrieves the instrument.
        if (MANUALLY_STOPPED.remove(villager)) {
            return;
        }

        // Spread idle checks across ticks even when villagers load together.
        if (Math.floorMod(villager.level().getGameTime() + villager.getId(), IDLE_CHECK_INTERVAL) == 0) {
            tryStart(villager);
        }
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof VillagerEntityMCA villager && !event.getLevel().isClientSide()) {
            PLAYING.remove(villager);
            MANUALLY_STOPPED.remove(villager);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PLAYING.clear();
        MANUALLY_STOPPED.clear();
    }

    private static boolean isStaying(VillagerEntityMCA villager) {
        return villager.getBrain().getMemory(MemoryModuleTypeMCA.STAYING).orElse(false);
    }

    private static void updatePlaying(VillagerEntityMCA villager, PlayingState state) {
        ItemStack currentMainHand = villager.getItemBySlot(EquipmentSlot.MAINHAND);
        if (!isStaying(villager) || villager.getVillagerBrain().isPanicking()) {
            stop(villager, state, currentMainHand);
            return;
        }

        if (!(currentMainHand.getItem() instanceof InstrumentItem)) {
            // Consume the trigger from the slot used to start playback after a retrieval.
            stop(villager, state, currentMainHand);
            SimpleContainer inventory = villager.getInventory();
            if (inventory.getItem(state.inventorySlot()).getItem() instanceof InstrumentItem) {
                inventory.removeItem(state.inventorySlot(), 1);
            }
            MANUALLY_STOPPED.add(villager);
            return;
        }

        if (villager.getInventory().getItem(state.inventorySlot()).isEmpty()) {
            stop(villager, state, currentMainHand);
        }
    }

    private static void tryStart(VillagerEntityMCA villager) {
        if (!isStaying(villager) || villager.getVillagerBrain().isPanicking()) {
            return;
        }
        ItemStack currentMainHand = villager.getItemBySlot(EquipmentSlot.MAINHAND);
        if (currentMainHand.getItem() instanceof InstrumentItem) {
            return;
        }

        SimpleContainer inventory = villager.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.getItem() instanceof InstrumentItem instrument) {
                ItemStack oldMainHand = currentMainHand.copy();
                ItemStack playbackStack = stack.copy();
                villager.setItemSlot(EquipmentSlot.MAINHAND, playbackStack);
                instrument.play(playbackStack, MELODY, villager.level(), villager);
                PLAYING.put(villager, new PlayingState(oldMainHand, playbackStack, slot));
                return;
            }
        }
    }

    private static void stop(VillagerEntityMCA villager, PlayingState state, ItemStack currentMainHand) {
        // Pause the original playback stack even if MCA cleared the hand.
        if (state.playbackStack().getItem() instanceof InstrumentItem instrument) {
            instrument.pause(state.playbackStack(), villager.level());
        }

        if (currentMainHand.isEmpty() || currentMainHand.getItem() instanceof InstrumentItem) {
            villager.setItemSlot(EquipmentSlot.MAINHAND, state.oldMainHand());
        }

        PLAYING.remove(villager);
    }

    private record PlayingState(ItemStack oldMainHand, ItemStack playbackStack, int inventorySlot) {
    }
}
