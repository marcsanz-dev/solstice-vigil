package com.marcsanz.dev.solsticevigil.item;

import com.marcsanz.dev.solsticevigil.net.OpenSheetsPayload;
import com.marcsanz.dev.solsticevigil.registry.ModContent;
import com.marcsanz.dev.solsticevigil.vigil.Awards;
import com.marcsanz.dev.solsticevigil.vigil.VigilManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.PacketDistributor;

/** El trofeo final. Fabricarlo completa el juego; en la mano enseña las hojas de estadísticas y deja empezar otra partida. */
public class TrophyItem extends HelpBlockItem {
    public TrophyItem(Block block, Properties properties) {
        super(block, properties, "tooltip.solsticevigil.frostheart_trophy");
    }

    /** Agachado se coloca; de pie, se lee. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        return player == null || player.isSecondaryUseActive() ? super.useOn(context) : open(player);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        return open(player);
    }

    /** También desde el trofeo colocado. */
    public static InteractionResult open(Player player) {
        if (player instanceof ServerPlayer reader) {
            sendSheets(reader, false);
            reader.level().playSound(null, reader.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    public static void sendSheets(ServerPlayer reader, boolean refresh) {
        VigilManager manager = VigilManager.withSheets(reader.level());
        if (reader.connection.hasChannel(OpenSheetsPayload.TYPE)) {
            PacketDistributor.sendToPlayer(reader, new OpenSheetsPayload(manager.recentSheets(), manager.firstRecentSheet(), refresh));
        }
    }

    /** Encima o colocado al alcance. */
    private static boolean hasTrophy(ServerPlayer player) {
        return player.getInventory().countItem(ModContent.FROSTHEART_TROPHY_ITEM.get()) > 0
            || BlockPos.betweenClosedStream(player.getBoundingBox().inflate(6)).anyMatch(pos -> player.level().getBlockState(pos).is(ModContent.FROSTHEART_TROPHY.get()));
    }

    /** Llega desde el botón: hace falta el trofeo a mano, haber terminado la partida anterior y que no haya una Vigil en marcha. */
    public static void startNewSheet(ServerPlayer player) {
        VigilManager manager = VigilManager.withSheets(player.level());
        if (!player.isAlive() || player.isSpectator() || !hasTrophy(player)) {
            return;
        }
        if (manager.newSheet()) {
            player.level().playSound(null, player.blockPosition(), ModContent.SOUND_PHASE.get(), SoundSource.PLAYERS, 0.8F, 1.3F);
            player.sendSystemMessage(Component.translatable("message.solsticevigil.sheet.new", manager.sheets().size()));
        } else {
            player.sendOverlayMessage(Component.translatable("message.solsticevigil.sheet.busy"));
        }
    }

    @Override
    public void onCraftedBy(ItemStack stack, Player player) {
        super.onCraftedBy(stack, player);
        if (!(player instanceof ServerPlayer crafter)) {
            return;
        }
        Awards.grant(crafter, "solstice_complete");
        var level = crafter.level();
        level.playSound(null, crafter.blockPosition(), ModContent.SOUND_VICTORY.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        level.sendParticles(ParticleTypes.END_ROD, crafter.getX(), crafter.getY() + 1.5, crafter.getZ(), 80, 1.5, 1.5, 1.5, 0.05);
        for (ServerPlayer each : level.players()) {
            each.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("message.solsticevigil.complete.hint", crafter.getDisplayName())));
            each.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("message.solsticevigil.complete")));
        }
        crafter.sendSystemMessage(Component.translatable("message.solsticevigil.sheet.hint"));
    }
}
