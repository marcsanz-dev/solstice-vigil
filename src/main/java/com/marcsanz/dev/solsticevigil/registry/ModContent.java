package com.marcsanz.dev.solsticevigil.registry;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlock;
import com.marcsanz.dev.solsticevigil.block.SolsticeHearthBlockEntity;
import com.marcsanz.dev.solsticevigil.block.VigilBrazierBlock;
import com.marcsanz.dev.solsticevigil.block.FrostheartTrophyBlock;
import com.marcsanz.dev.solsticevigil.entity.Cinderthief;
import com.marcsanz.dev.solsticevigil.entity.OldMotherRime;
import com.marcsanz.dev.solsticevigil.entity.Rimehauler;
import com.marcsanz.dev.solsticevigil.entity.Wicksnuffer;
import com.marcsanz.dev.solsticevigil.item.HelpItem;
import com.marcsanz.dev.solsticevigil.item.DawncoalItem;
import com.marcsanz.dev.solsticevigil.item.EmberData;
import com.marcsanz.dev.solsticevigil.item.LivingEmberItem;
import com.marcsanz.dev.solsticevigil.item.TrophyItem;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.advancements.predicates.BlockPredicate;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModContent {
    private static final String ID = SolsticeVigil.MOD_ID;
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
        DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    // Bloques
    public static final DeferredBlock<SolsticeHearthBlock> SOLSTICE_HEARTH = BLOCKS.registerBlock(
        "solstice_hearth", SolsticeHearthBlock::new,
        () -> BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5F, 3_600_000F).requiresCorrectToolForDrops()
            .sound(BlockSoundSets.STONE).noOcclusion().pushReaction(PushReaction.IMMOVEABLE)
            .lightLevel(state -> state.getValue(SolsticeHearthBlock.FIRE).light()));
    public static final DeferredBlock<VigilBrazierBlock> VIGIL_BRAZIER = BLOCKS.registerBlock(
        "vigil_brazier", VigilBrazierBlock::new,
        () -> BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F).requiresCorrectToolForDrops()
            .sound(BlockSoundSets.LANTERN).noOcclusion()
            .lightLevel(state -> VigilBrazierBlock.light(state.getValue(VigilBrazierBlock.HEAT))));
    public static final DeferredBlock<FrostheartTrophyBlock> FROSTHEART_TROPHY = BLOCKS.registerBlock(
        "frostheart_trophy", FrostheartTrophyBlock::new,
        () -> BlockBehaviour.Properties.of().mapColor(MapColor.ICE).strength(1.5F).sound(BlockSoundSets.GLASS).noOcclusion()
            .pushReaction(PushReaction.POPPED).lightLevel(state -> 7));

    // Entidades de bloque
    public static final Supplier<BlockEntityType<SolsticeHearthBlockEntity>> HEARTH_ENTITY = BLOCK_ENTITIES.register(
        "solstice_hearth", () -> new BlockEntityType<>(SolsticeHearthBlockEntity::new, SOLSTICE_HEARTH.get()));

    // Componentes
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<EmberData>> EMBER_DATA =
        COMPONENTS.registerComponentType("ember", b -> b.persistent(EmberData.CODEC).networkSynchronized(EmberData.STREAM_CODEC));

    // Objetos
    public static final DeferredItem<BlockItem> SOLSTICE_HEARTH_ITEM = ITEMS.registerSimpleBlockItem(SOLSTICE_HEARTH);
    public static final DeferredItem<BlockItem> VIGIL_BRAZIER_ITEM = ITEMS.registerSimpleBlockItem(VIGIL_BRAZIER);
    public static final DeferredItem<LivingEmberItem> LIVING_EMBER = ITEMS.registerItem(
        "living_ember", LivingEmberItem::new, () -> new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<DawncoalItem> DAWNCOAL = ITEMS.registerItem(
        "dawncoal", DawncoalItem::new, () -> new Item.Properties().fireResistant().rarity(Rarity.RARE));
    // Las cuatro piezas del trofeo, una por nivel
    public static final DeferredItem<HelpItem> EVERWICK = piece("everwick");
    public static final DeferredItem<HelpItem> STOLEN_SPARK = piece("stolen_spark");
    public static final DeferredItem<HelpItem> GLACIER_SHARD = piece("glacier_shard");
    public static final DeferredItem<HelpItem> FROSTHEART = piece("frostheart");
    public static final DeferredItem<BlockItem> FROSTHEART_TROPHY_ITEM = ITEMS.registerItem(
        "frostheart_trophy", p -> new TrophyItem(FROSTHEART_TROPHY.get(), p),
        () -> placeableInCamp(new Item.Properties().useBlockDescriptionPrefix().rarity(Rarity.EPIC)));

    // Criaturas
    public static final DeferredHolder<EntityType<?>, EntityType<Cinderthief>> CINDERTHIEF = ENTITIES.registerEntityType(
        "cinderthief", Cinderthief::new, MobCategory.MISC,
        b -> b.sized(0.6F, 1.0F).eyeHeight(0.8F).clientTrackingRange(8).noSave().noLootTable());
    public static final DeferredHolder<EntityType<?>, EntityType<Rimehauler>> RIMEHAULER = ENTITIES.registerEntityType(
        "rimehauler", Rimehauler::new, MobCategory.MISC,
        b -> b.sized(1.1F, 2.0F).eyeHeight(1.7F).clientTrackingRange(8).noSave().noLootTable());
    public static final DeferredHolder<EntityType<?>, EntityType<OldMotherRime>> OLD_MOTHER_RIME = ENTITIES.registerEntityType(
        "old_mother_rime", OldMotherRime::new, MobCategory.MISC,
        b -> b.sized(1.3F, 3.3F).eyeHeight(2.9F).clientTrackingRange(10).updateInterval(1).noSave().noLootTable());
    public static final DeferredHolder<EntityType<?>, EntityType<Wicksnuffer>> WICKSNUFFER = ENTITIES.registerEntityType(
        "wicksnuffer", Wicksnuffer::new, MobCategory.MISC,
        b -> b.sized(0.6F, 1.25F).eyeHeight(0.95F).clientTrackingRange(8).noSave().noLootTable());

    // Etiquetas
    public static final TagKey<Item> FUEL_MEDIUM = ITEMS.createTagKey("hearth_fuel/medium");
    public static final TagKey<Item> FUEL_LARGE = ITEMS.createTagKey("hearth_fuel/large");
    public static final TagKey<Item> IGNITERS = ITEMS.createTagKey("igniters");

    // Sonidos
    public static final Supplier<SoundEvent> SOUND_PHASE = sound("vigil.phase", 64);
    public static final Supplier<SoundEvent> SOUND_WARNING = sound("vigil.warning", 16);
    public static final Supplier<SoundEvent> SOUND_VICTORY = sound("vigil.victory", 64);
    public static final Supplier<SoundEvent> SOUND_DEFEAT = sound("vigil.defeat", 64);
    public static final Supplier<SoundEvent> SOUND_EMBER_TAKE = sound("ember.take", 16);
    public static final Supplier<SoundEvent> SOUND_EMBER_GIVE = sound("ember.give", 24);
    public static final Supplier<SoundEvent> SOUND_EMBER_DYING = sound("ember.dying", 8);
    public static final Supplier<SoundEvent> SOUND_BRAZIER_OUT = sound("brazier.out", 32);
    public static final Supplier<SoundEvent> SOUND_WICKSNUFFER_INHALE = sound("wicksnuffer.inhale", 24);
    public static final Supplier<SoundEvent> SOUND_WICKSNUFFER_BLOW = sound("wicksnuffer.blow", 24);
    public static final Supplier<SoundEvent> SOUND_WICKSNUFFER_HURT = sound("wicksnuffer.hurt", 16);

    public static final Supplier<SoundEvent> SOUND_WIND = sound("vigil.wind", 64);
    public static final Supplier<SoundEvent> SOUND_CINDERTHIEF_SCREECH = sound("cinderthief.screech", 32);
    public static final Supplier<SoundEvent> SOUND_CINDERTHIEF_LAUGH = sound("cinderthief.laugh", 32);
    public static final Supplier<SoundEvent> SOUND_ICE_SEAL = sound("ice.seal", 40);
    public static final Supplier<SoundEvent> SOUND_ICE_BREAK = sound("ice.break", 32);
    public static final Supplier<SoundEvent> SOUND_RIME_ARRIVE = sound("rime.arrive", 64);
    public static final Supplier<SoundEvent> SOUND_RIME_EXHALE = sound("rime.exhale", 48);
    public static final Supplier<SoundEvent> SOUND_RIME_EMBER = sound("rime.ember", 48);
    public static final Supplier<SoundEvent> SOUND_RIME_MELT = sound("rime.melt", 64);

    /** En el campamento se juega en modo aventura: los premios se pueden colocar igualmente en cualquier sitio. */
    private static Item.Properties placeableInCamp(Item.Properties properties) {
        return properties
            .component(DataComponents.CAN_PLACE_ON, new AdventureModePredicate(java.util.List.of(BlockPredicate.Builder.block().build())))
            .component(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.CAN_PLACE_ON, true));
    }

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.solsticevigil"))
            .icon(() -> SOLSTICE_HEARTH_ITEM.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                output.accept(SOLSTICE_HEARTH_ITEM.get());
                output.accept(VIGIL_BRAZIER_ITEM.get());
                output.accept(DAWNCOAL.get());
                output.accept(EVERWICK.get());
                output.accept(STOLEN_SPARK.get());
                output.accept(GLACIER_SHARD.get());
                output.accept(FROSTHEART.get());
                output.accept(FROSTHEART_TROPHY_ITEM.get());
            }).build());
    }

    private static DeferredItem<HelpItem> piece(String name) {
        return ITEMS.registerItem(name, p -> new HelpItem(p, "tooltip.solsticevigil." + name), () -> new Item.Properties().fireResistant().rarity(Rarity.EPIC));
    }

    private static Supplier<SoundEvent> sound(String name, float range) {
        return SOUNDS.register(name, id -> SoundEvent.createFixedRangeEvent(id, range));
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        COMPONENTS.register(bus);
        BLOCK_ENTITIES.register(bus);
        SOUNDS.register(bus);
        TABS.register(bus);
    }

    private ModContent() {}
}
