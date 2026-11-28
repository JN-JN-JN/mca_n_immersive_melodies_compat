package mca_n_immersive_melodies_compat;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import immersive_melodies.item.InstrumentItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.UUID;

/**
 * Registers /debug_play <uuid> for an Immersive Melodies compatibility mod.
 *
 * <p>The command changes server-synchronised ItemStack components instead of
 * playing a sound directly. This lets Immersive Melodies' normal client tick
 * code handle melody progress, note sounds, particles, and animation.</p>
 *
 * <p>Call {@link #register(CommandDispatcher)} from the loader-specific
 * command registration event of the compatibility mod.</p>
 */
public final class AcceptInstruments {
    // This melody is bundled with Immersive Melodies. Replace it with any
    // datapack melody id, for example ResourceLocation.parse("my_pack:melody/foo").
    // MelodyLoader keeps the resource extension in the identifier.
    private static final ResourceLocation DEBUG_MELODY =
            ResourceLocation.fromNamespaceAndPath("immersive_melodies", "melody/zelda_underworld.midi");

    private AcceptInstruments() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("debug_play")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("uuid", UuidArgument.uuid())
                        .executes(AcceptInstruments::execute)));
    }

    private static int execute(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        UUID uuid = UuidArgument.getUuid(context, "uuid");
        CommandSourceStack source = context.getSource();
        Entity entity = findEntity(source.getServer(), uuid);

        if (!(entity instanceof LivingEntity livingEntity)) {
            source.sendFailure(Component.literal("No living entity was found for UUID " + uuid));
            return 0;
        }

        ItemStack stack = findOrEquipInstrument(livingEntity);
        if (stack.isEmpty()) {
            source.sendFailure(Component.literal("No Immersive Melodies instrument is available"));
            return 0;
        }
        InstrumentItem instrument = (InstrumentItem) stack.getItem();
        instrument.play(stack, DEBUG_MELODY, livingEntity.level(), livingEntity);

        source.sendSuccess(() -> Component.literal("Started Immersive Melodies playback for " + uuid), true);
        return 1;
    }

    private static Entity findEntity(MinecraftServer server, UUID uuid) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(uuid);
            if (entity != null) {
                return entity;
            }
        }
        return null;
    }

    private static ItemStack findOrEquipInstrument(LivingEntity entity) {
        for (ItemStack handStack : entity.getHandSlots()) {
            if (handStack.getItem() instanceof InstrumentItem) {
                return handStack;
            }
        }

        // Do not link against immersive_melodies.Items.LUTE. That field is an
        // implementation detail and has changed between released versions.
        ResourceLocation luteId = ResourceLocation.fromNamespaceAndPath(
            "immersive_melodies", "lute");
        net.minecraft.world.item.Item lute = BuiltInRegistries.ITEM.get(luteId);
        if (lute == Items.AIR) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = lute.getDefaultInstance();
        entity.setItemSlot(EquipmentSlot.MAINHAND, stack);
        return stack;
    }
}