package com.csykes.searchlight;

import com.csykes.searchlight.datagen.SearchlightBlockTagsProvider;
import com.csykes.searchlight.features.centre_light.CentreLightBlock;
import com.csykes.searchlight.features.colour_lamp.ColourLampBlock;
import com.csykes.searchlight.features.colour_lamp_slab.ColourLampSlabBlock;
import com.csykes.searchlight.features.corner_light.CornerLightBlock;
import com.csykes.searchlight.features.edge_light.EdgeLightBlock;
import com.csykes.searchlight.features.lighting_director.LightingConfiguratorItem;
import com.csykes.searchlight.features.lighting_director.LightingDirectorBlock;
import com.csykes.searchlight.features.lighting_director.LightingDirectorBlockEntity;
import com.csykes.searchlight.features.lighting_director.LightingLinkerCardItem;
import com.csykes.searchlight.features.searchlight.SearchlightBlock;
import com.csykes.searchlight.features.searchlight.SearchlightBlockEntity;
import com.csykes.searchlight.features.searchlight.SearchlightLightSourceBlock;
import com.csykes.searchlight.features.searchlight.SearchlightLightSourceBlockEntity;
import com.csykes.searchlight.features.wall_light.WallLightBlock;
import com.csykes.searchlight.features.wall_light.WallLightBlockEntity;
import com.csykes.searchlight.integration.cc_tweaked.CCIntegration;
import com.csykes.searchlight.integration.dyenamics.DyenamicsIntegration;
import com.csykes.searchlight.network.*;
import com.csykes.searchlight.recipe.LampBrightnessRecipe;
import com.csykes.searchlight.utils.SearchlightUtil;
import com.csykes.searchlight.utils.lighting.*;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static com.csykes.searchlight.utils.lighting.AbstractLightBlock.LIT;
import static net.minecraft.world.level.block.SoundType.*;
import static net.minecraft.world.level.material.PushReaction.DESTROY;

@Mod(Searchlight.MODID)
public class Searchlight {
    public static final String MODID = "searchlight";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final int MAX_DISTANCE = 256;
    public static final ResourceLocation LIGHT_DATA_COMPONENT = ResourceLocation.fromNamespaceAndPath(MODID, "light_data_component");

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, MODID);

    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<LampBrightnessRecipe>> LAMP_BRIGHTNESS_RECIPE_SERIALIZER =
            RECIPE_SERIALIZERS.register("lamp_brightness", () -> new SimpleCraftingRecipeSerializer<>(LampBrightnessRecipe::new));

    public static final Map<String, DeferredBlock<Block>> WALL_LIGHTS = new LinkedHashMap<>();
    public static final Map<String, DeferredBlock<Block>> CORNER_LIGHTS = new LinkedHashMap<>();
    public static final Map<String, DeferredBlock<Block>> CENTRE_LIGHTS = new LinkedHashMap<>();
    public static final Map<String, DeferredBlock<Block>> EDGE_LIGHTS = new LinkedHashMap<>();
    public static final Map<String, DeferredBlock<Block>> COLOUR_LAMPS = new LinkedHashMap<>();
    public static final Map<String, DeferredBlock<Block>> COLOUR_SLAB_LAMPS = new LinkedHashMap<>();
    public static final Map<String, DeferredBlock<Block>> SEARCHLIGHTS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<? extends Item>> WALL_LIGHT_ITEMS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<? extends Item>> CORNER_LIGHTS_ITEMS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<? extends Item>> CENTRE_LIGHTS_ITEMS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<? extends Item>> EDGE_LIGHTS_ITEMS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<? extends Item>> COLOUR_LAMP_ITEMS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<? extends Item>> COLOUR_SLAB_ITEMS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<? extends Item>> SEARCHLIGHT_ITEMS = new LinkedHashMap<>();

    public static <T extends Block> DeferredBlock<T> registerBlockAndItem(String name, Function<BlockBehaviour.Properties, T> blockFactory, BlockBehaviour.Properties properties) {
        return registerBlockAndItem(name, blockFactory, properties, null, null, null);
    }

    public static <T extends Block> DeferredBlock<T> registerBlockAndItem(
            String name,
            Function<BlockBehaviour.Properties, T> blockFactory,
            BlockBehaviour.Properties properties,
            Map<String, DeferredBlock<Block>> blockMap,
            Map<String, DeferredItem<? extends Item>> itemMap,
            String postfix
    ) {
        DeferredBlock<T> block = BLOCKS.register(name, () -> blockFactory.apply(properties));
        DeferredItem<BlockItem> item = ITEMS.registerSimpleBlockItem(name, block);
        if (blockMap != null) {
            @SuppressWarnings("unchecked")
            DeferredBlock<Block> rawBlock = (DeferredBlock<Block>) block;
            blockMap.put(postfix, rawBlock);
        }
        if (itemMap != null) {
            itemMap.put(postfix, item);
        }
        return block;
    }

    public static BlockBehaviour.Properties wallLightProperties() {
        return BlockBehaviour.Properties.of()
                .lightLevel((state) -> state.hasProperty(LIT) && !state.getValue(LIT) ? 0 : 15)
                .strength(2.0f, 4.0f)
                .sound(STONE)
                .requiresCorrectToolForDrops()
                .noOcclusion();
    }

    public static BlockBehaviour.Properties searchlightProperties() {
        return BlockBehaviour.Properties.of()
                .lightLevel((state) -> state.hasProperty(LIT) && !state.getValue(LIT) ? 0 : 15)
                .pushReaction(DESTROY)
                .sound(METAL)
                .strength(2.0f, 4.0f)
                .requiresCorrectToolForDrops()
                .noOcclusion();
    }

    public static BlockBehaviour.Properties glassLightProperties() {
        return BlockBehaviour.Properties.of()
                .lightLevel((state) -> state.hasProperty(LIT) && !state.getValue(LIT) ? 0 : 15)
                .sound(GLASS)
                .strength(2.0f, 4.0f)
                .requiresCorrectToolForDrops()
                .noOcclusion();
    }

    private static void registerWallLight(String postfix) {
        registerBlockAndItem("wall_light_" + postfix, WallLightBlock::new, wallLightProperties(), WALL_LIGHTS, WALL_LIGHT_ITEMS, postfix);
    }

    private static void registerSearchlight(String postfix) {
        DyeColor blockColor = DyeColor.byName(postfix, DyeColor.WHITE);
        registerBlockAndItem("searchlight_" + postfix, props -> new SearchlightBlock(props, blockColor), searchlightProperties(), SEARCHLIGHTS, SEARCHLIGHT_ITEMS, postfix);
    }

    private static void registerCornerLight(String postfix) {
        DyeColor blockColor = DyeColor.byName(postfix, DyeColor.WHITE);
        registerBlockAndItem("corner_light_" + postfix, props -> new CornerLightBlock(props, blockColor), glassLightProperties(), CORNER_LIGHTS, CORNER_LIGHTS_ITEMS, postfix);
    }

    private static void registerEdgeLight(String postfix) {
        DyeColor blockColor = DyeColor.byName(postfix, DyeColor.WHITE);
        registerBlockAndItem("edge_light_" + postfix, props -> new EdgeLightBlock(props, blockColor), glassLightProperties(), EDGE_LIGHTS, EDGE_LIGHTS_ITEMS, postfix);
    }

    private static void registerCentreLight(String postfix) {
        DyeColor blockColor = DyeColor.byName(postfix, DyeColor.WHITE);
        registerBlockAndItem("centre_light_" + postfix, props -> new CentreLightBlock(props, blockColor), glassLightProperties(), CENTRE_LIGHTS, CENTRE_LIGHTS_ITEMS, postfix);
    }

    private static void registerColourLampLight(String postfix) {
        DyeColor blockColor = DyeColor.byName(postfix, DyeColor.WHITE);
        registerBlockAndItem("colour_lamp_" + postfix, props -> new ColourLampBlock(props, blockColor), glassLightProperties(), COLOUR_LAMPS, COLOUR_LAMP_ITEMS, postfix);
    }

    private static void registerColourLampSlabLight(String postfix) {
        DyeColor blockColor = DyeColor.byName(postfix, DyeColor.WHITE);
        registerBlockAndItem("colour_lamp_slab_" + postfix, props -> new ColourLampSlabBlock(props, blockColor), glassLightProperties(), COLOUR_SLAB_LAMPS, COLOUR_SLAB_ITEMS, postfix);
    }

    static {
        registerWallLight("iron");
        registerWallLight("copper");
        registerWallLight("prismarine");
        for (DyeColor color : DyeColor.values()) {
            registerWallLight(color.getName());
            registerCornerLight(color.getName());
            registerCentreLight(color.getName());
            registerEdgeLight(color.getName());
            registerColourLampLight(color.getName());
            registerColourLampSlabLight(color.getName());
            registerSearchlight(color.getName());
        }

        if (ModList.get().isLoaded("dyenamics")) {
            DyenamicsIntegration.init();
        }
    }

    public static final DeferredBlock<Block> SEARCHLIGHT_BLOCK = SEARCHLIGHTS.get("white");
    public static final DeferredItem<? extends Item> SEARCHLIGHT_ITEM = SEARCHLIGHT_ITEMS.get("white");

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallLightBlockEntity>> WALL_LIGHT_BE = BLOCK_ENTITY_TYPES.register("wall_light_entity", () -> {
        Block[] blocks = WALL_LIGHTS.values().stream().map(DeferredBlock::get).toArray(Block[]::new);
        return BlockEntityType.Builder.of(WallLightBlockEntity::new, blocks).build(null);
    });
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallLightBlockEntity>> CORNER_LIGHT_BE = BLOCK_ENTITY_TYPES.register("corner_light_entity", () -> {
        Block[] blocks = CORNER_LIGHTS.values().stream().map(DeferredBlock::get).toArray(Block[]::new);
        return BlockEntityType.Builder.of(WallLightBlockEntity::new, blocks).build(null);
    });
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallLightBlockEntity>> CENTRE_LIGHT_BE = BLOCK_ENTITY_TYPES.register("centre_light_entity", () -> {
        Block[] blocks = CENTRE_LIGHTS.values().stream().map(DeferredBlock::get).toArray(Block[]::new);
        return BlockEntityType.Builder.of(WallLightBlockEntity::new, blocks).build(null);
    });
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallLightBlockEntity>> COLOUR_LAMPS_BE = BLOCK_ENTITY_TYPES.register("colour_lamp_entity", () -> {
        Block[] blocks = COLOUR_LAMPS.values().stream().map(DeferredBlock::get).toArray(Block[]::new);
        return BlockEntityType.Builder.of(WallLightBlockEntity::new, blocks).build(null);
    });
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallLightBlockEntity>> COLOUR_LAMPS_SLAB_BE = BLOCK_ENTITY_TYPES.register("colour_lamp_slab_entity", () -> {
        Block[] blocks = COLOUR_SLAB_LAMPS.values().stream().map(DeferredBlock::get).toArray(Block[]::new);
        return BlockEntityType.Builder.of(WallLightBlockEntity::new, blocks).build(null);
    });

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WallLightBlockEntity>> EDGE_LIGHT_BE = BLOCK_ENTITY_TYPES.register("edge_light_entity", () -> {
        Block[] blocks = EDGE_LIGHTS.values().stream().map(DeferredBlock::get).toArray(Block[]::new);
        return BlockEntityType.Builder.of(WallLightBlockEntity::new, blocks).build(null);
    });
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SearchlightBlockEntity>> SEARCHLIGHT_BE = BLOCK_ENTITY_TYPES.register("searchlight_entity", () -> {
        Block[] blocks = SEARCHLIGHTS.values().stream().map(DeferredBlock::get).toArray(Block[]::new);
        return BlockEntityType.Builder.of(SearchlightBlockEntity::new, blocks).build(null);
    });

    public static final DeferredBlock<Block> LIGHTING_DIRECTOR_BLOCK = ModList.get().isLoaded("computercraft")
            ? BLOCKS.register("lighting_director", () -> new LightingDirectorBlock(BlockBehaviour.Properties.of()
            .sound(METAL)
            .strength(3.0f)
            .requiresCorrectToolForDrops()
            .noOcclusion()))
            : null;

    public static final DeferredItem<BlockItem> LIGHTING_DIRECTOR_ITEM = (LIGHTING_DIRECTOR_BLOCK != null)
            ? ITEMS.registerSimpleBlockItem("lighting_director", LIGHTING_DIRECTOR_BLOCK)
            : null;

    public static final DeferredItem<Item> LIGHTING_LINKER_CARD = ModList.get().isLoaded("computercraft")
            ? ITEMS.register("lighting_linker_card", () -> new LightingLinkerCardItem(new Item.Properties().stacksTo(1)))
            : null;

    public static final DeferredItem<Item> LIGHTING_CONFIGURATOR = ITEMS.register("lighting_configurator", () -> new LightingConfiguratorItem(new Item.Properties().stacksTo(1)));

    public static final DeferredBlock<Block> LIGHT_SOURCE_BLOCK = BLOCKS.register("searchlight_lightsource", () -> new SearchlightLightSourceBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.NONE)
            .replaceable()
            .noOcclusion()
            .noLootTable()
            .pushReaction(DESTROY)
            .lightLevel((state) -> 15)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SearchlightLightSourceBlockEntity>> LIGHT_SOURCE_BE = BLOCK_ENTITY_TYPES.register("searchlight_lightsource_entity", () -> BlockEntityType.Builder.of(SearchlightLightSourceBlockEntity::new, LIGHT_SOURCE_BLOCK.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LightingDirectorBlockEntity>> LIGHTING_DIRECTOR_BE = (LIGHTING_DIRECTOR_BLOCK != null)
            ? BLOCK_ENTITY_TYPES.register("lighting_director_entity", () -> BlockEntityType.Builder.of(LightingDirectorBlockEntity::new, LIGHTING_DIRECTOR_BLOCK.get()).build(null))
            : null;
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = CREATIVE_MODE_TABS.register("searchlight_tab", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.searchlight"))
            .icon(() -> SearchlightUtil.createCreativeTabStack(SEARCHLIGHT_ITEMS.get("white").get(), BrightnessStage.ULTRA))
            .displayItems((parameters, output) -> {

                if (LIGHTING_DIRECTOR_ITEM != null) {
                    output.accept(LIGHTING_DIRECTOR_ITEM.get());
                }
                if (LIGHTING_LINKER_CARD != null) {
                    output.accept(LIGHTING_LINKER_CARD.get());
                }
                if (LIGHTING_CONFIGURATOR != null) {
                    output.accept(LIGHTING_CONFIGURATOR.get());
                }
                WALL_LIGHT_ITEMS.values().forEach(item -> output.accept(SearchlightUtil.createCreativeTabStack(item.get(), BrightnessStage.ULTRA)));
                CORNER_LIGHTS_ITEMS.values().forEach(item -> output.accept(SearchlightUtil.createCreativeTabStack(item.get(), BrightnessStage.ULTRA)));
                CENTRE_LIGHTS_ITEMS.values().forEach(item -> output.accept(SearchlightUtil.createCreativeTabStack(item.get(), BrightnessStage.ULTRA)));
                EDGE_LIGHTS_ITEMS.values().forEach(item -> output.accept(SearchlightUtil.createCreativeTabStack(item.get(), BrightnessStage.ULTRA)));
                COLOUR_LAMP_ITEMS.values().forEach(item -> output.accept(SearchlightUtil.createCreativeTabStack(item.get(), BrightnessStage.ULTRA)));
                COLOUR_SLAB_ITEMS.values().forEach(item -> output.accept(SearchlightUtil.createCreativeTabStack(item.get(), BrightnessStage.ULTRA)));
                SEARCHLIGHT_ITEMS.values().forEach(item -> output.accept(SearchlightUtil.createCreativeTabStack(item.get(), BrightnessStage.ULTRA)));
            }).build());

    public Searchlight(IEventBus modEventBus) {
        modEventBus.addListener(this::registerCapabilities);
        modEventBus.addListener(this::gatherData);
        if (ModList.get().isLoaded("computercraft")) {
            modEventBus.addListener(this::registerPayloads);
        }

        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);
        BLOCK_ENTITY_TYPES.register(modEventBus);
        RECIPE_SERIALIZERS.register(modEventBus);
    }

    private void gatherData(GatherDataEvent event) {
        DataGenerator generator = event.getGenerator();
        PackOutput packOutput = generator.getPackOutput();

        generator.addProvider(
                event.includeServer(),
                new SearchlightBlockTagsProvider(packOutput, event.getLookupProvider(), event.getExistingFileHelper())
        );
    }

    private void registerPayloads(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar("searchlight");
        registrar.playToServer(
                SetLightAddressPayload.TYPE,
                SetLightAddressPayload.STREAM_CODEC,
                (payload, context) -> {
                    context.enqueueWork(() -> {
                        Player player = context.player();
                        Level level = player.level();
                        BlockPos pos = payload.pos();
                        BlockEntity be = level.getBlockEntity(pos);
                        if (be instanceof AddressableLight addressable) {
                            LightMode mode = LightMode.fromString(payload.mode());
                            BlockState state = level.getBlockState(pos);
                            if (state.getBlock() instanceof AbstractLightBlock alb && alb.isConnectingLight(state)) {
                                List<BlockPos> connected = alb.getConnectedLights(level, pos, state);
                                if (mode == LightMode.SEPARATE) {
                                    int base = 0;
                                    try {
                                        base = Integer.parseInt(payload.address());
                                    } catch (NumberFormatException ignored) {
                                    }
                                    for (int i = 0; i < connected.size(); i++) {
                                        BlockPos p = connected.get(i);
                                        BlockEntity targetBe = level.getBlockEntity(p);
                                        if (targetBe instanceof AddressableLight targetLight) {
                                            String assignedAddress = String.format("%03d", (base + i) % 1000);
                                            targetLight.setAddress(assignedAddress);
                                            targetLight.setLightMode(LightMode.SEPARATE);
                                            targetBe.setChanged();
                                            level.sendBlockUpdated(p, targetBe.getBlockState(), targetBe.getBlockState(), 3);
                                        }
                                    }
                                } else {
                                    for (BlockPos p : connected) {
                                        BlockEntity targetBe = level.getBlockEntity(p);
                                        if (targetBe instanceof AddressableLight targetLight) {
                                            targetLight.setAddress(payload.address());
                                            targetLight.setLightMode(mode);
                                            targetBe.setChanged();
                                            level.sendBlockUpdated(p, targetBe.getBlockState(), targetBe.getBlockState(), 3);
                                        }
                                    }
                                }
                            } else {
                                addressable.setAddress(payload.address());
                                addressable.setLightMode(mode);
                                be.setChanged();
                                level.sendBlockUpdated(pos, be.getBlockState(), be.getBlockState(), 3);
                            }
                        }
                    });
                }
        );
        registrar.playToServer(
                SetLightDirectionsPayload.TYPE,
                SetLightDirectionsPayload.STREAM_CODEC,
                (payload, context) -> {
                    context.enqueueWork(() -> {
                        Player player = context.player();
                        Level level = player.level();
                        BlockPos pos = payload.pos();
                        if (level.isLoaded(pos) && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) < 64.0) {
                            BlockState state = level.getBlockState(pos);
                            if (state.hasProperty(EdgeLightBlock.NORTH) && state.hasProperty(EdgeLightBlock.SOUTH)
                                    && state.hasProperty(EdgeLightBlock.EAST) && state.hasProperty(EdgeLightBlock.WEST)) {
                                BlockState newState = state
                                        .setValue(EdgeLightBlock.NORTH, payload.north())
                                        .setValue(EdgeLightBlock.SOUTH, payload.south())
                                        .setValue(EdgeLightBlock.EAST, payload.east())
                                        .setValue(EdgeLightBlock.WEST, payload.west());
                                level.setBlock(pos, newState, 3);
                                level.sendBlockUpdated(pos, state, newState, 3);
                                level.updateNeighborsAt(pos, newState.getBlock());
                            }
                        }
                    });
                }
        );
        registrar.playToServer(
                SetLightCornerPayload.TYPE,
                SetLightCornerPayload.STREAM_CODEC,
                (payload, context) -> {
                    context.enqueueWork(() -> {
                        Player player = context.player();
                        Level level = player.level();
                        BlockPos pos = payload.pos();
                        if (level.isLoaded(pos) && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) < 64.0) {
                            BlockState state = level.getBlockState(pos);
                            if (state.hasProperty(CornerLightBlock.CORNER)) {
                                try {
                                    CornerLightStage stage = CornerLightStage.valueOf(payload.corner().toUpperCase());
                                    BlockState newState = state.setValue(CornerLightBlock.CORNER, stage);
                                    level.setBlock(pos, newState, 3);
                                    level.sendBlockUpdated(pos, state, newState, 3);
                                    level.updateNeighborsAt(pos, newState.getBlock());
                                } catch (IllegalArgumentException ignored) {
                                }
                            }
                        }
                    });
                }
        );
        registrar.playToServer(
                SetLightTopBottomPayload.TYPE,
                SetLightTopBottomPayload.STREAM_CODEC,
                (payload, context) -> {
                    context.enqueueWork(() -> {
                        Player player = context.player();
                        Level level = player.level();
                        BlockPos pos = payload.pos();
                        if (level.isLoaded(pos) && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) < 64.0) {
                            BlockState state = level.getBlockState(pos);
                            BlockState newState = state;
                            if (state.hasProperty(EdgeLightBlock.FACE)) {
                                newState = newState.setValue(EdgeLightBlock.FACE, payload.isTopFacing() ? AttachFace.CEILING : AttachFace.FLOOR);
                            }
                            if (state.hasProperty(ColourLampSlabBlock.TOP_HALF)) {
                                newState = newState.setValue(ColourLampSlabBlock.TOP_HALF, payload.isTopFacing());
                            }
                            if (newState != state) {
                                level.setBlock(pos, newState, 3);
                                level.sendBlockUpdated(pos, state, newState, 3);
                                level.updateNeighborsAt(pos, newState.getBlock());
                            }
                        }
                    });
                }
        );
        registrar.playToServer(
                UnlinkDirectorLightPayload.TYPE,
                UnlinkDirectorLightPayload.STREAM_CODEC,
                (payload, context) -> {
                    context.enqueueWork(() -> {
                        Player player = context.player();
                        Level level = player.level();
                        BlockPos pos = payload.directorPos();
                        BlockEntity be = level.getBlockEntity(pos);
                        if (be instanceof LightingDirectorBlockEntity director) {
                            director.removeLinkedLight(payload.slot());
                        }
                    });
                }
        );
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        if (ModList.get().isLoaded("computercraft")) {
            try {
                CCIntegration.register(event);
            } catch (Throwable e) {
                LOGGER.error("Failed to register ComputerCraft integration", e);
            }
        }
    }
}