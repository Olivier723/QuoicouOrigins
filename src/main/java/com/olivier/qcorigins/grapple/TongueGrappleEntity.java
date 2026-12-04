package com.olivier.qcorigins.grapple;

import com.olivier.qcorigins.QuoicouOrigins;
import com.olivier.qcorigins.entities.ModEntities;
import net.minecraft.advancement.criterion.EnchantedItemCriterion;
import net.minecraft.block.pattern.CachedBlockPosition;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Pair;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class TongueGrappleEntity extends ProjectileEntity {

    public enum State { FLYING, STUCK_BLOCK, STUCK_ENTITY }

    private static final TrackedData<Byte> STATE =
        DataTracker.registerData(TongueGrappleEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Integer> TARGET_ID =
        DataTracker.registerData(TongueGrappleEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> SIZE_SCALE =
        DataTracker.registerData(TongueGrappleEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private static final float LAUNCH_SPEED = 2.5f;
    private static final int MAX_FLIGHT_TICKS = 40;      // 2 s de vol maximum
    private static final double STOP_DISTANCE = 1.5;     // le joueur "colle" en dessous de cette distance
    private static final double MAX_PULL_SPEED = 1.5;    // vitesse maximale du joueur tiré
    private static final double OBSTRUCTION_MARGIN = 0.15;   // marge devant le point d'accroche

    private Vec3d localOffset = Vec3d.ZERO;   // point d'impact relatif à l'entité touchée (serveur)
    private float maxLength = 32f;
    private float pullSpeed = 0.4f;
    private int flightTicks;
    private float sizeScale;

    private Consumer<Entity> onDetach;   // serveur uniquement, non sauvegardé
    private Predicate<Entity> ownerDetach;
    private Predicate<CachedBlockPosition> blockDetach;
    private Predicate<Entity> targetDetach;
    private Predicate<Pair<Entity, Entity>> bientityDetach;
    private BlockPos attachedBlock;   // serveur uniquement

    private Predicate<Entity> ownerAttach;
    private Predicate<CachedBlockPosition> blockAttach;
    private Predicate<Entity> targetAttach;
    private Predicate<Pair<Entity, Entity>> bientityAttach;

    public TongueGrappleEntity(EntityType<? extends TongueGrappleEntity> type, World world) {
        super(type, world);
        this.noClip = false;
    }

    // Constructeur de tir (serveur)
    public TongueGrappleEntity(World world, LivingEntity owner, float pullSpeed, float maxLength) {
        this(ModEntities.GRAPPLE_HOOK, world);
        this.pullSpeed = pullSpeed;
        this.maxLength = maxLength;
        this.sizeScale = sizeScale;
        this.setOwner(owner);

        Vec3d look = owner.getRotationVec(1.0F);
        this.setPosition(owner.getEyePos().add(look.multiply(0.5)));
        this.setVelocity(look.x, look.y, look.z, LAUNCH_SPEED, 0.0F);

    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(STATE, (byte) State.FLYING.ordinal());
        this.dataTracker.startTracking(TARGET_ID, -1);
        this.dataTracker.startTracking(SIZE_SCALE, 1.0F);
    }

    // ---- Accès pour le renderer et le pouvoir ----
    public State getState() {
        return State.values()[this.dataTracker.get(STATE)];
    }

    private void setState(State state) {
        this.dataTracker.set(STATE, (byte) state.ordinal());
    }

    @Nullable
    public Entity getAttachedEntity() {
        int id = this.dataTracker.get(TARGET_ID);
        return id < 0 ? null : this.getWorld().getEntityById(id);
    }

    public float getSizeScale() {
        return this.dataTracker.get(SIZE_SCALE);
    }

    public void setSizeScale(float scale) {
        this.dataTracker.set(SIZE_SCALE, scale);
    }

    // ---- Logique ----
    @Override
    public void tick() {
        super.tick();
        boolean server = !this.getWorld().isClient();
        Entity owner = this.getOwner();

        if (server && (owner == null || !owner.isAlive() || owner.getWorld() != this.getWorld())) {
            this.discard();
            return;
        }

        switch (getState()) {
            case FLYING -> {
                if (server) {
                    if (++flightTicks > MAX_FLIGHT_TICKS || this.distanceTo(owner) > maxLength) {
                        this.discard();
                        return;
                    }
                    HitResult hit = ProjectileUtil.getCollision(this, this::canHit);
                    if (hit.getType() != HitResult.Type.MISS) {
                        this.onCollision(hit);   // appelle onBlockHit ou onEntityHit
                        return;
                    }
                }
                this.setPosition(this.getPos().add(this.getVelocity()));
            }
            case STUCK_BLOCK -> {
                if (server) {
                    if (isObstructed(owner) || shouldDetach(owner)) { this.discard(); return; }
                    pullOwner(owner);
                }
            }
            case STUCK_ENTITY -> {
                if (!server) return;
                Entity target = getAttachedEntity();
                if (target == null || !target.isAlive()) { this.discard(); return; }

                Vec3d anchor = anchorPoint(target);
                this.setPosition(anchor);

                if (isObstructed(owner) || shouldDetach(owner)) { this.discard(); return; }
                pullOwner(owner);
            }
        }
    }

    private void pullOwner(Entity owner) {
        Vec3d center = owner.getPos().add(0, owner.getHeight() / 2.0, 0);
        Vec3d toHook = this.getPos().subtract(center);
        double dist = toHook.length();

        if (dist <= STOP_DISTANCE) {
            owner.setVelocity(Vec3d.ZERO);   // collé au point d'accroche
        } else {
            Vec3d v = owner.getVelocity().add(toHook.normalize().multiply(pullSpeed));
            if (v.length() > MAX_PULL_SPEED) v = v.normalize().multiply(MAX_PULL_SPEED);
            owner.setVelocity(v);
        }
        owner.velocityModified = true;
        owner.fallDistance = 0;

        // Le client contrôle la position du joueur : on envoie la vitesse explicitement
        if (owner instanceof ServerPlayerEntity player) {
            player.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(player));
        }
    }

    @Override
    protected void onBlockHit(BlockHitResult hit) {
        super.onBlockHit(hit);

        // Test si le bloc touché répond aux prédicats du champ block_attach_condition
        // S'il n'y a pas de conditions, le grappin peut s'attacher à tous les blocs
        CachedBlockPosition blockPos = new CachedBlockPosition(this.getWorld(), hit.getBlockPos(), true);
        if (blockAttach != null && !blockAttach.test(blockPos)) {
            this.discard();
            return;
        }

        this.attachedBlock = hit.getBlockPos();
        this.setPosition(hit.getPos());
        this.setVelocity(Vec3d.ZERO);
        setState(State.STUCK_BLOCK);
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        super.onEntityHit(hit);

        // Test si l'entité touchée répond aux prédicats du champ entity_attach_condition
        // S'il n'y a pas de conditions, le grappin peut s'attacher à toutes les entitées
        if (targetAttach != null && !targetAttach.test(hit.getEntity())) {
            this.discard();
            return;
        }

        Entity target = hit.getEntity();

        Vec3d impact = computeImpactPoint(target);
        Vec3d worldOffset = impact.subtract(target.getPos());
        this.localOffset = worldOffset.rotateY(bodyYawRad(target));   // monde -> repère de la cible
        QuoicouOrigins.LOGGER.info("[Grapple] offset = {}", localOffset);

        this.dataTracker.set(TARGET_ID, target.getId());
        this.setPosition(impact);
        this.setVelocity(Vec3d.ZERO);
        setState(State.STUCK_ENTITY);
    }

    /** Point où la trajectoire du crochet entre dans la boîte de la cible. */
    private Vec3d computeImpactPoint(Entity target) {
        Box box = target.getBoundingBox();
        Vec3d start = this.getPos();
        Vec3d end = start.add(this.getVelocity().multiply(1.5));   // un peu au-delà, pour être sûr de traverser

        Optional<Vec3d> hit = box.raycast(start, end);
        return hit.orElseGet(() -> new Vec3d(
            MathHelper.clamp(start.x, box.minX, box.maxX),
            MathHelper.clamp(start.y, box.minY, box.maxY),
            MathHelper.clamp(start.z, box.minZ, box.maxZ)));
    }

    /** Rotation du corps de la cible, en radians. */
    private static float bodyYawRad(Entity target) {
        float yaw = target instanceof LivingEntity living ? living.bodyYaw : target.getYaw();
        return yaw * ((float) Math.PI / 180F);
    }

    private Vec3d anchorPoint(Entity target) {
        Vec3d worldOffset = localOffset.rotateY(-bodyYawRad(target));   // repère de la cible -> monde
        return target.getPos().add(worldOffset);
    }

    // Le grappin ne survit pas à un redémarrage : rien à sauvegarder
    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) { }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) { }

    public void setOnDetach(Consumer<Entity> action) { this.onDetach = action; }

    @Override
    public void remove(RemovalReason reason) {
        if (!this.getWorld().isClient() && onDetach != null && this.getOwner() != null) {
            Consumer<Entity> action = onDetach;
            onDetach = null;                  // évite un double appel
            action.accept(this.getOwner());
        }
        super.remove(reason);
    }

    public void setDetachConditions(Predicate<Entity> owner, Predicate<CachedBlockPosition> block,
                                    Predicate<Entity> target, Predicate<Pair<Entity, Entity>> bientity) {
        this.ownerDetach = owner;
        this.blockDetach = block;
        this.targetDetach = target;
        this.bientityDetach = bientity;
    }

    public void setAttachConditions(Predicate<Entity> owner, Predicate<CachedBlockPosition> block,
                                    Predicate<Entity> target, Predicate<Pair<Entity, Entity>> bientity) {
        this.ownerAttach = owner;
        this.blockAttach = block;
        this.targetAttach = target;
        this.bientityAttach = bientity;
    }



    private boolean shouldDetach(Entity owner) {
        if (ownerDetach != null && ownerDetach.test(owner)) return true;

        if (getState() == State.STUCK_BLOCK && attachedBlock != null) {
            // Bloc cassé : on détache toujours
            QuoicouOrigins.LOGGER.debug("[shouldDetach] Target block : {}", this.getWorld().getBlockState(attachedBlock));
            if (this.getWorld().getBlockState(attachedBlock).isAir()) return true;
            if (blockDetach != null
                && blockDetach.test(new CachedBlockPosition(this.getWorld(), attachedBlock, true))) {
                return true;
            }
        }

        if (getState() == State.STUCK_ENTITY) {
            Entity target = getAttachedEntity();
            if (target != null) {
                if (targetDetach != null && targetDetach.test(target)) return true;
                if (bientityDetach != null && bientityDetach.test(new Pair<>(owner, target))) return true;
            }
        }
        return false;
    }

    /** Vrai si un bloc solide se trouve entre le propriétaire et le crochet. */
    private boolean isObstructed(Entity owner) {
        Vec3d start = owner.getEyePos();
        Vec3d end = this.getPos();
        Vec3d dir = end.subtract(start);
        double len = dir.length();
        if (len <= OBSTRUCTION_MARGIN * 2) return false;

        // On s'arrête juste avant le crochet, pour ignorer le bloc dans lequel il est planté
        Vec3d safeEnd = end.subtract(dir.normalize().multiply(OBSTRUCTION_MARGIN));

        BlockHitResult result = this.getWorld().raycast(new RaycastContext(
            start, safeEnd,
            RaycastContext.ShapeType.COLLIDER,
            RaycastContext.FluidHandling.NONE,
            this));
        return result.getType() == HitResult.Type.BLOCK;
    }
}