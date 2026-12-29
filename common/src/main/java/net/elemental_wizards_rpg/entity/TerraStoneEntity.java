package net.elemental_wizards_rpg.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.fx.ParticleHelper;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.impact.SpellImpacts;
import com.mrpg_lib.util.AllyHelper;
import net.elemental_wizards_rpg.entity.util.PeriodicAreaImpact;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TerraStoneEntity extends Entity {
    public static EntityType<TerraStoneEntity> ENTITY_TYPE;
    public static final int DAMAGE_INTERVAL = 20;
    private static final double ENCLOSED_VERTICAL_MARGIN = 2.0;

    private static final TrackedData<String> SPELL_ID_TRACKER = DataTracker.registerData(TerraStoneEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<Integer> TIME_TO_LIVE_TRACKER = DataTracker.registerData(TerraStoneEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> SCALE_TRACKER = DataTracker.registerData(TerraStoneEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private Identifier spellId;
    private UUID ownerUuid;
    private int timeToLive;
    private LivingEntity cachedOwner = null;
    @Nullable private SpellExecution.ImpactContext deliveryContext;

    @Nullable private Vec3d circleCenter;
    private float circleRadius;
    private int warmup;
    private boolean startedAttack;
    private int ticksLeft;
    private boolean playingAnimation;
    private int currentTick = 0;

    private Map<UUID, Integer> lastDamageTick = new HashMap<>();

    public TerraStoneEntity(EntityType<?> type, World world) {
        super(type, world);
        this.setBoundingBox(this.getDimensions(this.getPose()).getBoxAt(this.getPos()));
    }

    public void raise(LivingEntity owner, RegistryEntry<Spell> spellEntry, SpellExecution.ImpactContext context,
                      Vec3d circleCenter, float circleRadius, int lifetimeTicks, float scale) {
        this.spellId = spellEntry.getKey().get().getValue();
        this.getDataTracker().set(SPELL_ID_TRACKER, this.spellId.toString());
        this.ownerUuid = owner.getUuid();
        this.cachedOwner = owner;
        this.deliveryContext = context;
        this.timeToLive = lifetimeTicks;
        this.getDataTracker().set(TIME_TO_LIVE_TRACKER, this.timeToLive);
        this.getDataTracker().set(SCALE_TRACKER, scale);
        this.circleCenter = circleCenter;
        this.circleRadius = circleRadius;
        this.ticksLeft = this.timeToLive;
        this.warmup = 0;
        this.startedAttack = false;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(SPELL_ID_TRACKER, "");
        builder.add(TIME_TO_LIVE_TRACKER, 0);
        builder.add(SCALE_TRACKER, 1.0F);
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (data.equals(SCALE_TRACKER)) {
            this.calculateDimensions();
        }
        if (!this.getWorld().isClient()) return;
        var rawSpellId = this.getDataTracker().get(SPELL_ID_TRACKER);
        if (rawSpellId != null && !rawSpellId.isEmpty()) {
            this.spellId = Identifier.of(rawSpellId);
        }
        this.timeToLive = this.getDataTracker().get(TIME_TO_LIVE_TRACKER);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        if (nbt.contains("SpellId")) {
            String spellIdStr = nbt.getString("SpellId");
            if (!spellIdStr.isEmpty()) {
                this.spellId = Identifier.of(spellIdStr);
                this.getDataTracker().set(SPELL_ID_TRACKER, spellIdStr);
            }
        }
        if (nbt.containsUuid("Owner")) this.ownerUuid = nbt.getUuid("Owner");
        this.timeToLive = nbt.getInt("TimeToLive");
        if (nbt.contains("Scale")) this.getDataTracker().set(SCALE_TRACKER, nbt.getFloat("Scale"));
        this.warmup = nbt.getInt("Warmup");
        if (nbt.contains("CircleRadius")) {
            this.circleRadius = nbt.getFloat("CircleRadius");
            this.circleCenter = new Vec3d(nbt.getDouble("CenterX"), nbt.getDouble("CenterY"), nbt.getDouble("CenterZ"));
        }
        this.currentTick = nbt.getInt("CurrentTick");
        this.getDataTracker().set(TIME_TO_LIVE_TRACKER, this.timeToLive);
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        if (this.spellId != null) {
            nbt.putString("SpellId", this.spellId.toString());
        }
        if (this.ownerUuid != null) nbt.putUuid("Owner", this.ownerUuid);
        nbt.putInt("TimeToLive", this.timeToLive);
        nbt.putFloat("Scale", this.getRenderScale());
        nbt.putInt("Warmup", this.warmup);
        if (this.circleCenter != null) {
            nbt.putFloat("CircleRadius", this.circleRadius);
            nbt.putDouble("CenterX", this.circleCenter.x);
            nbt.putDouble("CenterY", this.circleCenter.y);
            nbt.putDouble("CenterZ", this.circleCenter.z);
        }
        nbt.putInt("CurrentTick", this.currentTick);
    }

    @Override
    public void tick() {
        super.tick();

        if (!this.getWorld().isClient) {
            var owner = this.getOwner();
            if (owner == null || owner.isRemoved() || !owner.isAlive()) {
                this.discard();
                return;
            }
        }

        if (this.getWorld().isClient) {
            if (!this.playingAnimation && this.timeToLive > 0) {
                this.playingAnimation = true;
                this.ticksLeft = this.timeToLive;
            }

            if (this.playingAnimation) {
                --this.ticksLeft;
            }
        } else {
            currentTick++;

            if (this.warmup > 0) {
                this.warmup--;
                return;
            }

            if (!this.startedAttack) {
                this.getWorld().sendEntityStatus(this, (byte) 4);
                this.startedAttack = true;
            }

            if (currentTick % DAMAGE_INTERVAL == 0) {
                dealDamage();
            }

            handleManualCollision();
            if (this.age > this.timeToLive) {
                this.discard();
            }
        }
    }

    private void handleManualCollision() {
        LivingEntity owner = this.getOwner();
        if (owner == null) return;

        List<LivingEntity> nearbyEntities = this.getWorld().getNonSpectatingEntities(
            LivingEntity.class,
            this.getBoundingBox().expand(0.5, 0.5 + ENCLOSED_VERTICAL_MARGIN, 0.5)
        );
        var hitBox = this.getBoundingBox().expand(0.5);
        RegistryEntry<Spell> spell = isFullyEmerged() ? getSpell() : null;

        for (LivingEntity entity : nearbyEntities) {
            if (entity == owner) continue;
            if (!AllyHelper.canHurt(owner, entity)) continue;
            boolean enclosed = isEnclosed(entity);
            boolean touching = hitBox.intersects(entity.getBoundingBox());
            if (!enclosed && !touching) continue;

            double deltaX = enclosed ? circleCenter.x - entity.getX() : entity.getX() - this.getX();
            double deltaZ = enclosed ? circleCenter.z - entity.getZ() : entity.getZ() - this.getZ();
            double distance = Math.sqrt(deltaX * deltaX + deltaZ * deltaZ);

            if (distance < 0.01) {
                deltaX = (Math.random() - 0.5) * 2;
                deltaZ = (Math.random() - 0.5) * 2;
                distance = Math.sqrt(deltaX * deltaX + deltaZ * deltaZ);
            }

            double pushStrength = 0.3;
            entity.setVelocity(entity.getVelocity().add((deltaX / distance) * pushStrength, 0.0, (deltaZ / distance) * pushStrength));
            entity.velocityModified = true;
            if (entity instanceof ServerPlayerEntity serverPlayer) {
                serverPlayer.networkHandler.send(new EntityVelocityUpdateS2CPacket(serverPlayer), null);
            }

            if (spell != null && touching) {
                hit(owner, entity, spell);
            }
        }
    }

    private boolean isEnclosed(LivingEntity entity) {
        if (circleCenter == null) return false;
        double deltaX = entity.getX() - circleCenter.x;
        double deltaZ = entity.getZ() - circleCenter.z;
        return deltaX * deltaX + deltaZ * deltaZ < circleRadius * circleRadius;
    }

    private void dealDamage() {
        if (!isFullyEmerged()) return;

        LivingEntity owner = this.getOwner();
        RegistryEntry<Spell> spell = getSpell();
        if (owner == null || spell == null) return;

        List<LivingEntity> targets = this.getWorld().getNonSpectatingEntities(
            LivingEntity.class,
            this.getBoundingBox().expand(0.5)
        );

        for (LivingEntity target : targets) {
            if (AllyHelper.canHurt(owner, target)) {
                hit(owner, target, spell);
            }
        }
    }

    private void hit(LivingEntity owner, LivingEntity target, RegistryEntry<Spell> spell) {
        Integer lastTick = lastDamageTick.get(target.getUuid());
        if (lastTick != null && currentTick - lastTick < DAMAGE_INTERVAL) return;

        SpellImpacts.performImpacts(owner.getWorld(), owner, target, owner, spell, spell.value().impacts,
                PeriodicAreaImpact.impactContext(owner, spell, deliveryContext).position(this.getPos()), false, null);
        lastDamageTick.put(target.getUuid(), currentTick);
        if (!spell.value().impacts.isEmpty()) {
            ParticleHelper.sendBatches(target, spell.value().impacts.get(0).visuals.particles);
        }
    }

    @Nullable
    private RegistryEntry<Spell> getSpell() {
        return this.spellId == null ? null : SpellRegistry.from(this.getWorld()).getEntry(this.spellId).orElse(null);
    }

    @Override
    public void handleStatus(byte status) {
        super.handleStatus(status);
        if (status == 4) {
            this.playingAnimation = true;
            this.ticksLeft = this.timeToLive;
        }
    }

    public float getAnimationProgress(float tickDelta) {
        if (!this.playingAnimation) {
            return 0.0F;
        }

        int elapsed = this.timeToLive - this.ticksLeft;
        float totalProgress = ((float) elapsed - tickDelta) / (float) this.timeToLive;

        if (totalProgress < 0.1F) {
            return totalProgress * 10.0F;
        } else if (totalProgress > 0.9F) {
            return 1.0F - ((totalProgress - 0.9F) * 10.0F);
        } else {
            return 1.0F;
        }
    }

    private boolean isFullyEmerged() {
        float progress = (float) this.age / (float) this.timeToLive;
        return progress >= 0.1F && progress <= 0.9F;
    }

    @Nullable
    public LivingEntity getOwner() {
        if (cachedOwner != null && cachedOwner.isAlive()) {
            return cachedOwner;
        }
        if (ownerUuid != null && getWorld() instanceof ServerWorld sw) {
            Entity e = sw.getEntity(ownerUuid);
            if (e instanceof LivingEntity living) {
                cachedOwner = living;
                return living;
            }
        }
        return null;
    }

    public float getRenderScale() {
        return this.getDataTracker().get(SCALE_TRACKER);
    }

    @Override
    public EntityDimensions getDimensions(EntityPose pose) {
        return super.getDimensions(pose).scaled(getRenderScale());
    }

    @Override
    public boolean isCollidable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeHitByProjectile() {
        return this.isAlive();
    }

    @Override
    public boolean collidesWith(Entity other) {
        var owner = this.getOwner();
        if (owner == null) {
            return super.collidesWith(other);
        }
        if (other == owner) {
            return false;
        }
        if (other instanceof LivingEntity) {
            return AllyHelper.canHurt(owner, other);
        }
        return super.collidesWith(other);
    }

}
