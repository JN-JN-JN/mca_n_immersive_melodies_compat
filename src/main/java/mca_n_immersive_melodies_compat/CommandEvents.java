package mca_n_immersive_melodies_compat;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Registers compatibility commands on NeoForge's game event bus. */
@EventBusSubscriber(
        modid = McaNImmersiveMelodiesCompatMod.MODID,
        bus = EventBusSubscriber.Bus.GAME
)
public final class CommandEvents {
    private CommandEvents() {
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        AcceptInstruments.register(event.getDispatcher());
        McaNImmersiveMelodiesCompatMod.LOGGER.info("Registered /debug_play command");
    }
}
