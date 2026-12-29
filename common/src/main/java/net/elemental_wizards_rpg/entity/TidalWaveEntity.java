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
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.elemental_wizards_rpg.entity.util.PeriodicAreaImpact;
import net.spell_engine.internals.SpellParameters;
import com.mrpg_lib.util.AllyHelper;

import java.util.UUID;
import net.minecraft.registry.entry.RegistryEntry;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.internals.SpellExecution;
import org.jetbrains.annotations.Nullable;

import static net.elemental_wizards_rpg.ElementalMod.MOD_ID;

public class TidalWaveEntity extends Entity {
    public static EntityType<TidalWaveEntity> ENTITY_TYPE;
    private static final float DEFAULT_MAX_DISTANCE = 16.0F;
    private static final float MOVEMENT_SPEED = 0.4F;
    private static final int DAMAGE_INTERVAL = 15;

    public static final int SUBMERGING_DURATION = 5;
    public static final int HIDDEN_DURATION = 10;
    public static final int EMERGING_DURATION = 5;

    private enum WaveState {
        MOVING_FORWARD,
        SUBMERGING,
        HIDDEN,
        EMERGING,
        MOVING_BACKWARD
    }

    private static final TrackedData<String> SPELL_ID_TRACKER = DataTracker.registerData(TidalWaveEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<Integer> TIME_TO_LIVE_TRACKER = DataTracker.registerData(TidalWaveEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> SCALE_TRACKER = DataTracker.registerData(TidalWaveEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> WAVE_STATE_TRACKER = DataTracker.registerData(TidalWaveEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> DIRECTION_YAW_TRACKER = DataTracker.registerData(TidalWaveEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> STATE_TICK_TRACKER = DataTracker.registerData(TidalWaveEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private float maxDistance = DEFAULT_MAX_DISTANCE;
    private Identifier spellId;
    private UUID ownerUuid;
    private int timeToLive;
    private LivingEntity cachedOwner = null;
    @Nullable private SpellExecution.ImpactContext deliveryContext;
    private Vec3d movementDirection;
    private Vec3d startPosition;
    private WaveState waveState = WaveState.MOVING_FORWARD;
    private java.util.Map<Integer, Integer> lastDamageTick = new java.util.HashMap<>();
    private int currentTick = 0;
    private int stateTick = 0;

    public TidalWaveEntity(EntityType<? extends Entity> entityType, World world) {
        super(entityType, world);
        this.calculateDimensions();
    }

    public void launch(LivingEntity owner, RegistryEntry<Spell> spellEntry, SpellExecution.ImpactContext context,
                       float yaw, int lifetimeTicks, float scale) {
        this.spellId = spellEntry.getKey().get().getValue();
        this.getDataTracker().set(SPELL_ID_TRACKER, this.spellId.toString());
        this.ownerUuid = owner.getUuid();
        this.cachedOwner = owner;
        this.deliveryContext = context;
        this.timeToLive = lifetimeTicks;
        this.getDataTracker().set(TIME_TO_LIVE_TRACKER, this.timeToLive);
        this.getDataTracker().set(SCALE_TRACKER, scale);

        this.setNoGravity(true);
        this.startPosition = this.getPos();

        float yawRadians = (float) Math.toRadians(yaw);

        double dirX = -Math.sin(yawRadians);
        double dirZ = Math.cos(yawRadians);

        this.movementDirection = new Vec3d(dirX, 0, dirZ).normalize().multiply(MOVEMENT_SPEED);

        this.setYaw(yaw);
        this.prevYaw = yaw;
        this.getDataTracker().set(DIRECTION_YAW_TRACKER, yaw);

        this.maxDistance = SpellParameters.getRangeCurved(owner, spellEntry, context.charge());

        this.waveState = WaveState.MOVING_FORWARD;
        this.stateTick = 0;
        this.getDataTracker().set(WAVE_STATE_TRACKER, 0);
        this.getDataTracker().set(STATE_TICK_TRACKER, 0);

        this.calculateDimensions();
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(SPELL_ID_TRACKER, "");
        builder.add(TIME_TO_LIVE_TRACKER, 0);
        builder.add(SCALE_TRACKER, 1.0F);
        builder.add(WAVE_STATE_TRACKER, 0);
        builder.add(DIRECTION_YAW_TRACKER, 0.0F);
        builder.add(STATE_TICK_TRACKER, 0);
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
        int stateOrdinal = this.getDataTracker().get(WAVE_STATE_TRACKER);
        this.waveState = WaveState.values()[stateOrdinal];
        this.stateTick = this.getDataTracker().get(STATE_TICK_TRACKER);

        float dirYaw = this.getDataTracker().get(DIRECTION_YAW_TRACKER);
        float yawRadians = (float) Math.toRadians(dirYaw);
        double dirX = -Math.sin(yawRadians);
        double dirZ = Math.cos(yawRadians);
        if (this.movementDirection == null) {
            this.movementDirection = new Vec3d(dirX, 0, dirZ).normalize().multiply(MOVEMENT_SPEED);
            if (this.waveState == WaveState.EMERGING || this.waveState == WaveState.MOVING_BACKWARD) {
                this.movementDirection = this.movementDirection.negate();
            }
        }
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        if (nbt.contains("SpellId")) {
            String spellIdStr = nbt.getString("SpellId");
            if (!spellIdStr.isEmpty()) {
                this.spellId = Identifier.of(spellIdStr);
            }
        }

        if (nbt.containsUuid("Owner")) this.ownerUuid = nbt.getUuid("Owner");
        this.timeToLive = nbt.getInt("TimeToLive");
        if (nbt.contains("Scale")) this.getDataTracker().set(SCALE_TRACKER, nbt.getFloat("Scale"));
        this.currentTick = nbt.getInt("CurrentTick");
        if (nbt.contains("MaxDistance")) this.maxDistance = nbt.getFloat("MaxDistance");
        this.stateTick = nbt.getInt("StateTick");
        this.waveState = WaveState.values()[nbt.getInt("WaveState")];

        if (nbt.contains("DirectionYaw")) {
            float dirYaw = nbt.getFloat("DirectionYaw");
            this.setYaw(dirYaw);
            this.prevYaw = dirYaw;
        }

        if (nbt.contains("DirectionX")) {
            this.movementDirection = new Vec3d(
                nbt.getDouble("DirectionX"),
                nbt.getDouble("DirectionY"),
                nbt.getDouble("DirectionZ")
            );
        }

        if (nbt.contains("StartX")) {
            this.startPosition = new Vec3d(
                nbt.getDouble("StartX"),
                nbt.getDouble("StartY"),
                nbt.getDouble("StartZ")
            );
        }

        if (this.spellId != null) {
            this.getDataTracker().set(SPELL_ID_TRACKER, this.spellId.toString());
        }
        this.getDataTracker().set(TIME_TO_LIVE_TRACKER, this.timeToLive);
        this.getDataTracker().set(WAVE_STATE_TRACKER, this.waveState.ordinal());
        this.getDataTracker().set(STATE_TICK_TRACKER, this.stateTick);

        if (this.movementDirection != null) {
            float yaw = (float) Math.toDegrees(Math.atan2(-this.movementDirection.x, this.movementDirection.z));
            this.getDataTracker().set(DIRECTION_YAW_TRACKER, yaw);
        }
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        if (this.spellId != null) {
            nbt.putString("SpellId", this.spellId.toString());
        }

        if (this.ownerUuid != null) nbt.putUuid("Owner", this.ownerUuid);
        nbt.putInt("TimeToLive", this.timeToLive);
        nbt.putFloat("Scale", this.getRenderScale());
        nbt.putInt("CurrentTick", this.currentTick);
        nbt.putFloat("MaxDistance", this.maxDistance);
        nbt.putInt("StateTick", this.stateTick);
        nbt.putInt("WaveState", this.waveState.ordinal());
        nbt.putFloat("DirectionYaw", this.getDataTracker().get(DIRECTION_YAW_TRACKER));

        if (this.movementDirection != null) {
            nbt.putDouble("DirectionX", this.movementDirection.x);
            nbt.putDouble("DirectionY", this.movementDirection.y);
            nbt.putDouble("DirectionZ", this.movementDirection.z);
        }

        if (this.startPosition != null) {
            nbt.putDouble("StartX", this.startPosition.x);
            nbt.putDouble("StartY", this.startPosition.y);
            nbt.putDouble("StartZ", this.startPosition.z);
        }
    }
    private int idleSoundTick = 0;
    @Override
    public void tick() {
        super.tick();

        var world = this.getWorld();
        if (world.isClient) return;
        if (idleSoundTick-- <= 0) {
            world.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_INSIDE, SoundCategory.PLAYERS, 1.5F, 1F);
            idleSoundTick = 60;
        }


        if (!this.getWorld().isClient()) {
            currentTick++;

            var owner = this.getOwner();
            if (owner == null || owner.isRemoved() || !owner.isAlive()) {
                this.discard();
                return;
            }
        }

        if (!this.getWorld().isClient() && movementDirection != null && startPosition != null) {
            double distanceFromStart = this.getPos().distanceTo(startPosition);

            switch (waveState) {
                case MOVING_FORWARD -> {
                    if (distanceFromStart >= maxDistance) {
                        waveState = WaveState.SUBMERGING;
                        stateTick = 0;
                    } else {
                        this.setPosition(this.getPos().add(movementDirection));
                        if (currentTick % DAMAGE_INTERVAL == 0) damageEntities();
                    }
                }
                case SUBMERGING -> {
                    stateTick++;
                    if (stateTick >= SUBMERGING_DURATION) {
                        waveState = WaveState.HIDDEN;
                        stateTick = 0;
                    }
                }
                case HIDDEN -> {
                    stateTick++;
                    if (stateTick >= HIDDEN_DURATION) {
                        waveState = WaveState.EMERGING;
                        stateTick = 0;
                        movementDirection = movementDirection.negate();
                    }
                }
                case EMERGING -> {
                    stateTick++;
                    if (stateTick >= EMERGING_DURATION) {
                        waveState = WaveState.MOVING_BACKWARD;
                        stateTick = 0;
                    }
                }
                case MOVING_BACKWARD -> {
                    if (distanceFromStart <= 1.0) {
                        if (this.age >= this.timeToLive) {
                            this.discard();
                            return;
                        }
                        waveState = WaveState.MOVING_FORWARD;
                        stateTick = 0;
                        movementDirection = movementDirection.negate();
                    }
                    this.setPosition(this.getPos().add(movementDirection));
                    if (currentTick % DAMAGE_INTERVAL == 0) damageEntities();
                }
            }

            this.getDataTracker().set(WAVE_STATE_TRACKER, waveState.ordinal());
            this.getDataTracker().set(STATE_TICK_TRACKER, stateTick);
        }
    }

    private void damageEntities() {
        var owner = this.getOwner();
        if (owner == null || this.spellId == null) return;
        var spell = SpellRegistry.from(this.getWorld()).getEntry(this.spellId).orElse(null);
        if (spell == null) return;

        float margin = 3.0F * getRenderScale();
        Box damageBox = this.getBoundingBox().expand(margin, 0, margin);
        PeriodicAreaImpact.apply(this.getWorld(), owner, this, damageBox,
                spell, deliveryContext,
                entity -> {
                    if (entity == owner) return false;
                    if (!AllyHelper.canHurt(owner, entity)) return false;
                    int entityId = entity.getId();
                    Integer lastTick = lastDamageTick.get(entityId);
                    if (lastTick != null && currentTick - lastTick < 10) return false;
                    lastDamageTick.put(entityId, currentTick);
                    return true;
                },
                this.getPos(), true, null);
    }

    public int getWaveStateOrdinal() {
        return this.getDataTracker().get(WAVE_STATE_TRACKER);
    }

    public int getStateTick() {
        return this.getDataTracker().get(STATE_TICK_TRACKER);
    }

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
        return EntityDimensions.changing(5.5F, 1.5F).scaled(getRenderScale());
    }

    @Override
    public boolean isCollidable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
