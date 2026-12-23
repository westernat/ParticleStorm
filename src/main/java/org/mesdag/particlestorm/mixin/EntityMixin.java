package org.mesdag.particlestorm.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import org.jetbrains.annotations.Nullable;
import org.mesdag.particlestorm.api.AddDefaultVariableEvent;
import org.mesdag.particlestorm.api.MolangInstance;
import org.mesdag.particlestorm.data.molang.VariableTable;
import org.mesdag.particlestorm.data.molang.compiler.value.Variable;
import org.mesdag.particlestorm.mixed.IPSEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.Hashtable;
import java.util.function.Function;

@Mixin(Entity.class)
public abstract class EntityMixin implements IPSEntity {
    @Unique
    private VariableTable particlestorm$variableTable;

    @Override
    public VariableTable particlestorm$getVariableTable() {
        if (particlestorm$variableTable == null) {
            Entity self = (Entity) (Object) this;
            LivingEntity living = self instanceof LivingEntity l ? l : null;
            Mob mob = self instanceof Mob m ? m : null;
            Player player = self instanceof Player p ? p : null;

            Hashtable<String, Variable> variables = new Hashtable<>();
            this.particlestorm$variableTable = new VariableTable(variables, null) {
                private final java.util.Set<String> resolved = new java.util.HashSet<>();

                @Override
                public float getValue(String name, MolangInstance instance) {
                    Variable variable = getVariable(name);
                    return variable == null ? 0 : variable.get(instance);
                }

                @Override
                public @Nullable Variable getVariable(String name) {
                    Variable variable = variables.get(name);
                    if (variable == null && resolved.add(name)) {
                        variable = EntityMixin.particlestorm$createVariable(name, self, living, mob, player);
                        if (variable != null) {
                            variables.put(name, variable);
                        }
                    }
                    if (variable == null && parent != null) {
                        return parent.getVariable(name);
                    }
                    return variable;
                }

                @Override
                public Variable computeIfAbsent(String name, Function<String, Variable> function) {
                    getVariable(name);
                    return super.computeIfAbsent(name, function);
                }
            };
            NeoForge.EVENT_BUS.post(new AddDefaultVariableEvent.Entity(particlestorm$variableTable, self));
        }
        return particlestorm$variableTable;
    }

    @Unique
    private static @Nullable Variable particlestorm$createVariable(String name, Entity self, @Nullable LivingEntity living, @Nullable Mob mob, @Nullable Player player) {
        return switch (name) {
            case "variable.entity_scale", "query.scale", "query.model_scale" -> new Variable(name, p -> living != null ? living.getScale() : 1);
            case "query.body_x_rotation" -> new Variable(name, p -> living != null ? 0 : self.getViewXRot(0));
            case "query.body_y_rotation" -> new Variable(name, p -> living != null ? living.yBodyRot : self.getViewYRot(0));
            case "query.cardinal_facing" -> new Variable(name, p -> self.getDirection().get3DDataValue());
            case "query.cardinal_facing_2d" -> new Variable(name, p -> {
                int direction = self.getDirection().get3DDataValue();
                return direction < 2 ? 6 : direction;
            });
            case "query.has_collision" -> new Variable(name, p -> self.noPhysics ? 0 : 1);
            case "query.has_gravity" -> new Variable(name, p -> self.isNoGravity() ? 0 : 1);
            case "query.has_owner" -> new Variable(name, p -> self instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null ? 1 : 0);
            case "query.has_player_rider" -> new Variable(name, p -> self.hasPassenger(Player.class::isInstance) ? 1 : 0);
            case "query.has_rider" -> new Variable(name, p -> self.isVehicle() ? 1 : 0);
            case "query.has_target" -> new Variable(name, p -> mob != null && mob.getTarget() != null ? 1 : 0);
            case "query.get_actor_info_id" -> new Variable(name, p -> self.getId());
            case "query.is_alive" -> new Variable(name, p -> self.isAlive() ? 1 : 0);
            case "query.is_angry" -> new Variable(name, p -> self instanceof NeutralMob neutralMob && neutralMob.isAngry() ? 1 : 0);
            case "query.is_attached" -> new Variable(name, p -> self.isPassenger() || self.getVehicle() != null ? 1 : 0);
            case "query.is_attached_to_entity" -> new Variable(name, p -> self.getVehicle() != null ? 1 : 0);
            case "query.is_breathing" -> new Variable(name, p -> self.getAirSupply() >= self.getMaxAirSupply() ? 1 : 0);
            case "query.is_carrying_block" -> new Variable(name, p -> self instanceof EnderMan enderman && enderman.getCarriedBlock() != null ? 1 : 0);
            case "query.is_chested" -> new Variable(name, p -> self instanceof AbstractChestedHorse horse && horse.hasChest() ? 1 : 0);
            case "query.is_crawling" -> new Variable(name, p -> self.isVisuallyCrawling() ? 1 : 0);
            case "query.is_fire_immune" -> new Variable(name, p -> self.getType().fireImmune() ? 1 : 0);
            case "query.is_gliding" -> new Variable(name, p -> living != null && living.isFallFlying() ? 1 : 0);
            case "query.is_invisible" -> new Variable(name, p -> self.isInvisible() ? 1 : 0);
            case "query.is_in_contact_with_water" -> new Variable(name, p -> self.isInWaterRainOrBubble() ? 1 : 0);
            case "query.is_in_lava" -> new Variable(name, p -> self.isInLava() ? 1 : 0);
            case "query.is_in_water" -> new Variable(name, p -> self.isInWater() ? 1 : 0);
            case "query.is_in_water_or_rain" -> new Variable(name, p -> self.isInWaterOrRain() ? 1 : 0);
            case "query.is_leashed" -> new Variable(name, p -> self instanceof Leashable leashable && leashable.isLeashed() ? 1 : 0);
            case "query.is_levitating" -> new Variable(name, p -> living != null && living.hasEffect(MobEffects.LEVITATION) ? 1 : 0);
            case "query.is_moving" -> new Variable(name, p -> self.getDeltaMovement().lengthSqr() > 1.0E-7 ? 1 : 0);
            case "query.is_on_fire" -> new Variable(name, p -> self.isOnFire() ? 1 : 0);
            case "query.is_onfire" -> new Variable(name, p -> self.isOnFire() ? 1 : 0);
            case "query.is_on_ground" -> new Variable(name, p -> self.onGround() ? 1 : 0);
            case "query.is_powered" -> new Variable(name, p -> self instanceof PowerableMob powerable && powerable.isPowered() ? 1 : 0);
            case "query.is_riding" -> new Variable(name, p -> self.isPassenger() ? 1 : 0);
            case "query.is_saddled" -> new Variable(name, p -> self instanceof Saddleable saddleable && saddleable.isSaddled() ? 1 : 0);
            case "query.is_selected_item" -> new Variable(name, p -> player != null && !player.getMainHandItem().isEmpty() ? 1 : 0);
            case "query.is_sheared" -> new Variable(name, p -> self instanceof Sheep sheep && sheep.isSheared() ? 1 : 0);
            case "query.is_silent" -> new Variable(name, p -> self.isSilent() ? 1 : 0);
            case "query.is_sitting" -> new Variable(name, p -> self instanceof TamableAnimal tameable && tameable.isInSittingPose() ? 1 : 0);
            case "query.is_sleeping" -> new Variable(name, p -> living != null && living.isSleeping() ? 1 : 0);
            case "query.is_sneaking" -> new Variable(name, p -> self.isCrouching() ? 1 : 0);
            case "query.is_spectator" -> new Variable(name, p -> self.isSpectator() ? 1 : 0);
            case "query.is_sprinting" -> new Variable(name, p -> self.isSprinting() ? 1 : 0);
            case "query.is_swimming" -> new Variable(name, p -> self.isSwimming() ? 1 : 0);
            case "query.is_tamed" -> new Variable(name, p -> self instanceof TamableAnimal tameable && tameable.isTame() ? 1 : 0);
            case "query.is_using_item" -> new Variable(name, p -> living != null && living.isUsingItem() ? 1 : 0);
            case "query.is_wall_climbing" -> new Variable(name, p -> living != null && living.onClimbable() ? 1 : 0);
            case "query.movement_direction" -> new Variable(name, p -> {
                Vec3 movement = self.getDeltaMovement();
                return movement.lengthSqr() > 1.0E-7 ? Direction.getNearest(movement).get3DDataValue() : 6;
            });
            case "query.on_fire_time" -> new Variable(name, p -> self.getRemainingFireTicks());
            case "query.rider_body_x_rotation" -> new Variable(name, p -> {
                if (!self.isVehicle()) return 0;
                Entity passenger = self.getFirstPassenger();
                if (passenger == null) return 0;
                return passenger instanceof LivingEntity ? 0 : passenger.getViewXRot(0);
            });
            case "query.rider_body_y_rotation" -> new Variable(name, p -> {
                if (!self.isVehicle()) return 0;
                Entity passenger = self.getFirstPassenger();
                if (passenger == null) return 0;
                return passenger instanceof LivingEntity rider ? rider.yBodyRot : passenger.getViewYRot(0);
            });
            case "query.rider_head_x_rotation" -> new Variable(name, p -> {
                Entity passenger = self.getFirstPassenger();
                return passenger instanceof LivingEntity rider ? rider.getViewXRot(0) : 0;
            });
            case "query.rider_head_y_rotation" -> new Variable(name, p -> {
                Entity passenger = self.getFirstPassenger();
                return passenger instanceof LivingEntity rider ? rider.getViewYRot(0) : 0;
            });
            case "query.vertical_speed" -> new Variable(name, p -> (float) self.getDeltaMovement().y);
            case "query.yaw_speed" -> new Variable(name, p -> self.getYRot() - self.yRotO);
            case "query.sneak_amount" -> new Variable(name, p -> self.isCrouching() ? 1 : 0);
            case "query.fuse_time" -> new Variable(name, p -> self instanceof net.minecraft.world.entity.monster.Creeper creeper ? creeper.getSwelling(0) : 0);
            case "query.swell_amount" -> new Variable(name, p -> self instanceof net.minecraft.world.entity.monster.Creeper creeper ? creeper.getSwelling(0) : 0);
            case "query.swelling_dir" -> new Variable(name, p -> self instanceof net.minecraft.world.entity.monster.Creeper creeper ? creeper.getSwellDir() : 0);
            case "query.blocking" -> new Variable(name, p -> living != null && living.isBlocking() ? 1 : 0);
            case "query.death_ticks" -> new Variable(name, p -> living == null ? 0 : living.deathTime);
            case "query.equipment_count" -> new Variable(name, p -> {
                if (living == null) return 0;
                int count = 0;
                for (ItemStack stack : living.getArmorSlots()) {
                    if (!stack.isEmpty()) count++;
                }
                return count;
            });
            case "query.ground_speed" -> new Variable(name, p -> (float) self.getDeltaMovement().horizontalDistance());
            case "query.has_head_gear" -> new Variable(name, p -> living != null && !living.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? 1 : 0);
            case "query.head_x_rotation" -> new Variable(name, p -> living != null ? living.getViewXRot(0) : 0);
            case "query.head_y_rotation" -> new Variable(name, p -> living != null ? living.getViewYRot(0) : 0);
            case "query.head_is_in_water" -> new Variable(name, p -> living != null && living.isEyeInFluidType(NeoForgeMod.WATER_TYPE.value()) ? 1 : 0);
            case "query.health" -> new Variable(name, p -> living != null ? living.getHealth() : 0);
            case "query.hurt_direction" -> new Variable(name, p -> living != null ? living.getHurtDir() : 0);
            case "query.hurt_time" -> new Variable(name, p -> living != null ? living.hurtTime : 0);
            case "query.invulnerable_ticks" -> new Variable(name, p -> living != null ? living.invulnerableTime : 0);
            case "query.is_baby" -> new Variable(name, p -> living != null && living.isBaby() ? 1 : 0);
            case "query.is_enchanted" -> new Variable(name, p -> living != null && living.getMainHandItem().isEnchanted() ? 1 : 0);
            case "query.is_stackable" -> new Variable(name, p -> living != null && living.getMainHandItem().isStackable() ? 1 : 0);
            case "query.main_hand_item_max_duration" -> new Variable(name, p -> living != null ? living.getMainHandItem().getUseDuration(living) : 0);
            case "query.main_hand_item_use_duration" -> new Variable(name, p -> living != null && living.getUsedItemHand() == InteractionHand.MAIN_HAND ? living.getTicksUsingItem() / 20F : 0);
            case "query.item_in_use_duration" -> new Variable(name, p -> living != null ? living.getTicksUsingItem() / 20F : 0);
            case "query.item_max_use_duration" -> new Variable(name, p -> living != null ? living.getMainHandItem().getUseDuration(living) : 0);
            case "query.item_remaining_use_duration" -> new Variable(name, p -> {
                if (living == null || !living.isUsingItem()) return 0;
                return (living.getUseItem().getUseDuration(living) - living.getTicksUsingItem()) / 20F;
            });
            case "query.max_durability" -> new Variable(name, p -> living != null ? living.getMainHandItem().getMaxDamage() : 0);
            case "query.remaining_durability" -> new Variable(name, p -> {
                if (living == null) return 0;
                ItemStack stack = living.getMainHandItem();
                return stack.isDamageableItem() ? stack.getMaxDamage() - stack.getDamageValue() : 1;
            });
            case "query.max_health" -> new Variable(name, p -> living != null ? living.getMaxHealth() : 0);
            case "query.modified_distance_moved" -> new Variable(name, p -> self.walkDist);
            case "query.modified_move_speed" -> new Variable(name, p -> living != null ? living.getSpeed() : 0);
            case "query.sleep_rotation" -> new Variable(name, p -> living != null && living.getBedOrientation() != null ? living.getBedOrientation().toYRot() : 0);
            case "query.time_since_last_damage" -> new Variable(name, p -> {
                if (living == null) return 0;
                int timestamp = living.getLastHurtByMobTimestamp();
                return timestamp <= 0 ? 0 : (self.tickCount - timestamp) / 20F;
            });
            case "query.walk_distance" -> new Variable(name, p -> self.walkDist);
            case "query.was_last_hurt_by_player" -> new Variable(name, p -> living != null && living.getLastHurtByMob() instanceof Player ? 1 : 0);
            case "query.was_last_hurt_by_other" -> new Variable(name, p -> living != null && living.getLastHurtByMob() != null && !(living.getLastHurtByMob() instanceof Player) ? 1 : 0);
            case "query.eye_target_x_rotation" -> new Variable(name, p -> self.getViewXRot(0));
            case "query.eye_target_y_rotation" -> new Variable(name, p -> self.getViewYRot(0));
            case "query.target_x_rotation" -> new Variable(name, p -> self.getViewXRot(0));
            case "query.target_y_rotation" -> new Variable(name, p -> self.getViewYRot(0));
            case "query.can_climb" -> new Variable(name, p -> mob != null && !mob.isNoAi() && mob.getNavigation() instanceof WallClimberNavigation ? 1 : 0);
            case "query.can_fly" -> new Variable(name, p -> mob != null && !mob.isNoAi() && mob.getNavigation() instanceof FlyingPathNavigation ? 1 : 0);
            case "query.can_swim" ->
                    new Variable(name, p -> mob != null && !mob.isNoAi() && (mob.getNavigation() instanceof WaterBoundPathNavigation || mob.getNavigation() instanceof AmphibiousPathNavigation) ? 1 : 0);
            case "query.can_walk" ->
                    new Variable(name, p -> mob != null && !mob.isNoAi() && (mob.getNavigation() instanceof GroundPathNavigation || mob.getNavigation() instanceof AmphibiousPathNavigation) ? 1 : 0);
            default -> null;
        };
    }
}