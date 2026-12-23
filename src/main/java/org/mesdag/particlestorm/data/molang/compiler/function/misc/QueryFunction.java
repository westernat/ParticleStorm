package org.mesdag.particlestorm.data.molang.compiler.function.misc;

import net.minecraft.client.Camera;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;
import org.mesdag.particlestorm.ParticleStorm;
import org.mesdag.particlestorm.api.MolangInstance;
import org.mesdag.particlestorm.data.molang.compiler.MathValue;
import org.mesdag.particlestorm.data.molang.compiler.function.MathFunction;
import org.mesdag.particlestorm.data.molang.compiler.value.StringValue;

/// Generic implementation for the parameterized Molang `query.*` functions.
///
/// Most query functions need a reference to the current [MolangInstance] and the already-compiled
/// arguments, so they are implemented as small static evaluators and registered through
/// [#factory(String, int, Evaluator)] or [#zero(String, int)].
public final class QueryFunction extends MathFunction {
    @FunctionalInterface
    public interface Evaluator {
        float evaluate(MathValue[] args, MolangInstance instance);
    }

    private final String name;
    private final int minArgs;
    private final MathValue[] args;
    private final Evaluator evaluator;

    private QueryFunction(String name, int minArgs, MathValue[] args, Evaluator evaluator) {
        // MathFunction's constructor validates using getMinArgs(); minArgs is only assigned afterwards,
        // so validation of the real minimum is done below.
        super(args);
        this.name = name;
        this.minArgs = minArgs;
        this.args = args;
        this.evaluator = evaluator;
        if (args.length < minArgs) {
            throw new IllegalArgumentException(String.format("Function '%s' at least %s arguments. Only %s given!", name, minArgs, args.length));
        }
    }

    public static MathFunction.Factory<QueryFunction> factory(String name, int minArgs, Evaluator evaluator) {
        return values -> new QueryFunction(name, minArgs, values, evaluator);
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public boolean isMutable(MathValue... values) {
        // Queries read live game state even when all of their arguments are constants.
        return true;
    }

    @Override
    public void markImmutable() {
        // Queries are never cacheable.
    }

    @Override
    public float compute(MolangInstance instance) {
        return evaluator.evaluate(args, instance);
    }

    @Override
    public int getMinArgs() {
        return minArgs;
    }

    @Override
    public MathValue[] getArgs() {
        return args;
    }

    private static float value(MathValue[] args, int index, MolangInstance instance) {
        return index < args.length ? args[index].get(instance) : 0;
    }

    private static @Nullable String string(MathValue[] args, int index) {
        return index < args.length && args[index] instanceof StringValue(String value) ? value : null;
    }

    private static @Nullable LivingEntity living(MolangInstance instance) {
        return instance.getAttachedEntity() instanceof LivingEntity living ? living : null;
    }

    private static @Nullable Entity entity(MolangInstance instance) {
        return instance.getAttachedEntity();
    }

    private static BlockPos rootPos(MolangInstance instance) {
        return BlockPos.containing(instance.getEmitter().getPosition());
    }

    private static BlockPos attachedBlockPos(MolangInstance instance) {
        return instance.getAttached() instanceof BlockEntity blockEntity ? blockEntity.getBlockPos() : rootPos(instance);
    }

    private static ResourceLocation id(String value) {
        if (value.startsWith("#")) {
            value = value.substring(1);
        }
        return ResourceLocation.parse(value);
    }

    private static TagKey<Biome> biomeTag(String value) {
        return TagKey.create(Registries.BIOME, id(value));
    }

    private static @Nullable EquipmentSlot slot(@Nullable String value, @Nullable EquipmentSlot fallback) {
        if (value == null) {
            return fallback;
        }
        return switch (value.toLowerCase()) {
            case "0", "main_hand", "slot.weapon.mainhand", "mainhand" -> EquipmentSlot.MAINHAND;
            case "1", "off_hand", "slot.weapon.offhand", "offhand" -> EquipmentSlot.OFFHAND;
            case "head", "slot.armor.head" -> EquipmentSlot.HEAD;
            case "chest", "slot.armor.chest" -> EquipmentSlot.CHEST;
            case "legs", "slot.armor.legs" -> EquipmentSlot.LEGS;
            case "feet", "slot.armor.feet" -> EquipmentSlot.FEET;
            case "body", "slot.armor.body" -> EquipmentSlot.BODY;
            default -> fallback;
        };
    }

    private static EquipmentSlot slot(MathValue[] args, MolangInstance instance) {
        if (0 == args.length) {
            return EquipmentSlot.MAINHAND;
        }
        MathValue arg = args[0];
        if (arg instanceof StringValue(String value)) {
            return slot(value, EquipmentSlot.MAINHAND);
        }
        return (int) arg.get(instance) == 0 ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
    }

    private static @Nullable EquipmentSlot armorSlot(MathValue[] args, MolangInstance instance) {
        if (0 == args.length) {
            return null;
        }
        int slot = Mth.floor(args[0].get(instance));
        return switch (slot) {
            case 0 -> EquipmentSlot.HEAD;
            case 1 -> EquipmentSlot.CHEST;
            case 2 -> EquipmentSlot.LEGS;
            case 3 -> EquipmentSlot.FEET;
            default -> null;
        };
    }

    private static ItemStack itemInSlot(MolangInstance instance, @Nullable EquipmentSlot slot) {
        LivingEntity living = living(instance);
        return living == null || slot == null ? ItemStack.EMPTY : living.getItemBySlot(slot);
    }

    // region world / block queries

    public static float aboveTopSolid(MathValue[] args, MolangInstance instance) {
        int x = Mth.floor(value(args, 0, instance));
        int z = Mth.floor(value(args, 1, instance));
        return instance.getLevel().getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
    }

    public static float heightmap(MathValue[] args, MolangInstance instance) {
        int x = Mth.floor(value(args, 0, instance));
        int z = Mth.floor(value(args, 1, instance));
        return instance.getLevel().getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
    }

    public static float blockHasTags(MathValue[] args, MolangInstance instance, boolean all) {
        BlockPos pos = BlockPos.containing(value(args, 0, instance), value(args, 1, instance), value(args, 2, instance));
        return hasTags(instance.getLevel().getBlockState(pos), args, all);
    }

    public static float neighborBlockHasTags(MathValue[] args, MolangInstance instance, boolean all) {
        BlockPos pos = rootPos(instance).offset(
                Mth.floor(value(args, 0, instance)),
                Mth.floor(value(args, 1, instance)),
                Mth.floor(value(args, 2, instance))
        );
        return hasTags(instance.getLevel().getBlockState(pos), args, all);
    }

    private static float hasTags(BlockState state, MathValue[] args, boolean all) {
        for (int i = 3; i < args.length; i++) {
            String name = string(args, i);
            if (name == null) {
                return 0;
            }
            boolean has = state.is(BlockTags.create(id(name)));
            if (all && !has) {
                return 0;
            }
            if (!all && has) {
                return 1;
            }
        }
        return all ? 1 : 0;
    }

    public static float hasBlockState(MathValue[] args, MolangInstance instance) {
        String name = string(args, 0);
        if (name == null) {
            return 0;
        }
        try {
            BlockStateParser.BlockResult result = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), name, false);
            BlockState state = instance.getLevel().getBlockState(attachedBlockPos(instance));
            boolean match = name.contains("[") ? state == result.blockState() : state.is(result.blockState().getBlock());
            return match ? 1 : 0;
        } catch (Exception ignored) {
            return 0;
        }
    }

    // endregion

    // region math / utility queries

    public static float inRange(MathValue[] args, MolangInstance instance) {
        float v = value(args, 0, instance);
        float min = value(args, 1, instance);
        float max = value(args, 2, instance);
        return v >= min && v <= max ? 1 : 0;
    }

    public static float cameraDistanceRangeLerp(MathValue[] args, MolangInstance instance) {
        float a = value(args, 0, instance);
        float b = value(args, 1, instance);
        if (a == b) {
            return 0;
        }
        var root = instance.getAttached() != null ? instance.getAttached().getPos() : instance.getPosition();
        float distance = (float) Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(root);
        return Mth.clamp((distance - a) / (b - a), 0.0F, 1.0F);
    }

    public static float cameraRotation(MathValue[] args, MolangInstance instance) {
        int axis = Mth.floor(value(args, 0, instance));
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        return switch (axis) {
            case 0 -> camera.getXRot();
            case 1 -> camera.getYRot();
            default -> 0;
        };
    }

    public static float graphicsModeIsAny(MathValue[] args, MolangInstance instance) {
        GraphicsStatus status = Minecraft.getInstance().options.graphicsMode().get();
        for (int i = 0; i < args.length; i++) {
            String mode = string(args, i);
            if (mode == null) {
                continue;
            }
            boolean match = switch (status) {
                case FAST -> mode.equalsIgnoreCase("simple") || mode.equalsIgnoreCase("fast");
                case FANCY -> mode.equalsIgnoreCase("fancy");
                case FABULOUS -> mode.equalsIgnoreCase("deferred") || mode.equalsIgnoreCase("raytraced")
                        || mode.equalsIgnoreCase("fabulous");
            };
            if (match) {
                return 1;
            }
        }
        return 0;
    }

    public static float lastInputModeIsAny(MathValue[] args, MolangInstance instance) {
        InputType inputType = Minecraft.getInstance().getLastInputType();
        for (int i = 0; i < args.length; i++) {
            String mode = string(args, i);
            if (mode == null) {
                continue;
            }
            boolean match = switch (mode.toLowerCase()) {
                case "keyboard_and_mouse", "keyboard_mouse", "keyboard" -> inputType.isKeyboard() || inputType.isMouse();
                case "touch" -> inputType.name().equals("TOUCH");
                case "gamepad", "controller" -> inputType.name().equals("GAMEPAD");
                case "none" -> inputType == InputType.NONE;
                default -> false;
            };
            if (match) {
                return 1;
            }
        }
        return 0;
    }

    public static float all(MathValue[] args, MolangInstance instance) {
        float first = value(args, 0, instance);
        for (int i = 1; i < args.length; i++) {
            if (value(args, i, instance) != first) {
                return 0;
            }
        }
        return 1;
    }

    public static float any(MathValue[] args, MolangInstance instance) {
        float first = value(args, 0, instance);
        for (int i = 1; i < args.length; i++) {
            if (value(args, i, instance) == first) {
                return 1;
            }
        }
        return args.length == 1 ? 1 : 0;
    }

    public static float approxEq(MathValue[] args, MolangInstance instance) {
        float first = value(args, 0, instance);
        for (int i = 1; i < args.length; i++) {
            if (Math.abs(value(args, i, instance) - first) > 1.0E-5F) {
                return 0;
            }
        }
        return 1;
    }

    public static float averageFrameTime(MathValue[] args, MolangInstance instance) {
        int fps = Minecraft.getInstance().getFps();
        return fps <= 0 ? 0 : 1.0F / fps;
    }

    public static float count(MathValue[] args, MolangInstance instance) {
        return args.length;
    }

    public static float log(MathValue[] args, MolangInstance instance) {
        ParticleStorm.LOGGER.info("Molang query.log: {}", value(args, 0, instance));
        return 0;
    }

    public static float noise(MathValue[] args, MolangInstance instance) {
        double x = value(args, 0, instance);
        double y = args.length > 1 ? value(args, 1, instance) : 0;
        double z = args.length > 2 ? value(args, 2, instance) : 0;
        double n = Math.sin(x * 12.9898D + y * 78.233D + z * 37.719D) * 43758.5453D;
        return (float) Mth.frac(n);
    }

    // endregion

    // region item / equipment queries

    public static float hasArmorSlot(MathValue[] args, MolangInstance instance) {
        EquipmentSlot slot = armorSlot(args, instance);
        return slot == null || itemInSlot(instance, slot).isEmpty() ? 0 : 1;
    }

    public static float armorDamageSlot(MathValue[] args, MolangInstance instance) {
        EquipmentSlot slot = armorSlot(args, instance);
        ItemStack stack = itemInSlot(instance, slot);
        return stack.isEmpty() ? 0 : stack.getDamageValue();
    }

    public static float armorColorSlot(MathValue[] args, MolangInstance instance) {
        EquipmentSlot slot = armorSlot(args, instance);
        ItemStack stack = itemInSlot(instance, slot);
        return stack.isEmpty() ? 0 : DyedItemColor.getOrDefault(stack, -1);
    }

    public static float isItemEquipped(MathValue[] args, MolangInstance instance) {
        EquipmentSlot slot = slot(args, instance);
        return itemInSlot(instance, slot).isEmpty() ? 0 : 1;
    }

    public static float itemIsCharged(MathValue[] args, MolangInstance instance) {
        EquipmentSlot slot = slot(args, instance);
        return CrossbowItem.isCharged(itemInSlot(instance, slot)) ? 1 : 0;
    }

    public static float isItemNameAny(MathValue[] args, MolangInstance instance) {
        LivingEntity living = living(instance);
        if (living == null || args.length == 0) {
            return 0;
        }
        int first = 0;
        EquipmentSlot slot = EquipmentSlot.MAINHAND;
        String firstArg = string(args, 0);
        if (firstArg != null && (firstArg.contains("_") || firstArg.contains(".") || firstArg.equals("0") || firstArg.equals("1"))) {
            EquipmentSlot parsed = slot(firstArg, null);
            if (parsed != null) {
                slot = parsed;
                first = 1;
            }
        }
        ItemStack stack = living.getItemBySlot(slot);
        if (first >= args.length) {
            return 0;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        for (int i = first; i < args.length; i++) {
            String name = string(args, i);
            if (name == null) {
                continue;
            }
            if (name.isEmpty()) {
                if (stack.isEmpty()) {
                    return 1;
                }
            } else if (!stack.isEmpty() && itemId.equals(id(name))) {
                return 1;
            }
        }
        return 0;
    }

    public static float equippedItemTags(MathValue[] args, MolangInstance instance, boolean all) {
        LivingEntity living = living(instance);
        if (living == null || args.length == 0) {
            return 0;
        }
        EquipmentSlot equipmentSlot = slot(args, instance);
        ItemStack stack = living.getItemBySlot(equipmentSlot);
        for (int i = 1; i < args.length; i++) {
            String name = string(args, i);
            if (name == null) {
                return 0;
            }
            boolean has = stack.is(ItemTags.create(id(name)));
            if (all && !has) {
                return 0;
            }
            if (!all && has) {
                return 1;
            }
        }
        return all ? 1 : 0;
    }

    // endregion

    // region entity / biome queries

    public static float headXRotation(MathValue[] args, MolangInstance instance) {
        LivingEntity living = living(instance);
        return living == null ? 0 : living.getViewXRot(0);
    }

    public static float headYRotation(MathValue[] args, MolangInstance instance) {
        LivingEntity living = living(instance);
        return living == null ? 0 : living.getViewYRot(0);
    }

    public static float isNameAny(MathValue[] args, MolangInstance instance) {
        Entity entity = entity(instance);
        if (entity == null) {
            return 0;
        }
        String name = entity.getCustomName() != null ? entity.getCustomName().getString() : entity.getName().getString();
        for (int i = 0; i < args.length; i++) {
            String check = string(args, i);
            if (check != null && check.equals(name)) {
                return 1;
            }
        }
        return 0;
    }

    public static float isRidingAnyEntityOfType(MathValue[] args, MolangInstance instance) {
        Entity entity = entity(instance);
        Entity vehicle = entity == null ? null : entity.getVehicle();
        if (vehicle == null) {
            return 0;
        }
        ResourceLocation typeId = BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.getType());
        for (int i = 0; i < args.length; i++) {
            String name = string(args, i);
            if (name != null && typeId.equals(id(name))) {
                return 1;
            }
        }
        return 0;
    }

    public static float entityBiomeHasTags(MathValue[] args, MolangInstance instance, boolean all) {
        Entity entity = entity(instance);
        if (entity == null) {
            return 0;
        }
        return hasBiomeTags(BlockPos.containing(entity.position()), args, all, instance.getLevel());
    }

    public static float entityBiomeHasAnyIdentifier(MathValue[] args, MolangInstance instance) {
        Entity entity = entity(instance);
        if (entity == null) {
            return 0;
        }
        String current = instance.getLevel().getBiome(BlockPos.containing(entity.position()))
                .unwrapKey().map(key -> key.location().toString()).orElse("");
        for (int i = 0; i < args.length; i++) {
            String name = string(args, i);
            if (name != null && current.equals(id(name).toString())) {
                return 1;
            }
        }
        return 0;
    }

    public static float hasBiomeTags(MathValue[] args, MolangInstance instance, boolean all) {
        return hasBiomeTags(rootPos(instance), args, all, instance.getLevel());
    }

    private static float hasBiomeTags(BlockPos pos, MathValue[] args, boolean all, Level level) {
        var biome = level.getBiome(pos);
        for (int i = 0; i < args.length; i++) {
            String name = string(args, i);
            if (name == null) {
                return 0;
            }
            boolean has = biome.is(biomeTag(name));
            if (all && !has) {
                return 0;
            }
            if (!all && has) {
                return 1;
            }
        }
        return all ? 1 : 0;
    }

    public static float allOrAnyTags(MathValue[] args, MolangInstance instance, boolean all) {
        BlockState state = instance.getAttached() instanceof BlockEntity blockEntity ? blockEntity.getBlockState() : null;
        ItemStack stack = ItemStack.EMPTY;
        if (state == null) {
            LivingEntity living = living(instance);
            if (living != null) {
                stack = living.getMainHandItem();
            }
        }
        for (int i = 0; i < args.length; i++) {
            String name = string(args, i);
            if (name == null) {
                return 0;
            }
            ResourceLocation tagId = id(name);
            boolean has = state != null ? state.is(BlockTags.create(tagId)) : stack.is(ItemTags.create(tagId));
            if (all && !has) {
                return 0;
            }
            if (!all && has) {
                return 1;
            }
        }
        return all ? 1 : 0;
    }

    public static float getActorInfoId(MathValue[] args, MolangInstance instance) {
        Entity entity = entity(instance);
        return entity == null ? 0 : entity.getId();
    }

    // endregion
}
