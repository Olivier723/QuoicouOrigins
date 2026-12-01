package com.olivier.qcorigins.grapple;

import com.olivier.qcorigins.QuoicouOrigins;
import com.olivier.qcorigins.entities.ModEntities;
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
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class TongueGrappleEntity extends ProjectileEntity {

    public enum State { FLYING, STUCK_BLOCK, STUCK_ENTITY }

    private static final TrackedData<Byte> STATE =
        DataTracker.registerData(TongueGrappleEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Integer> TARGET_ID =
        DataTracker.registerData(TongueGrappleEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private static final float LAUNCH_SPEED = 2.5f;
    private static final int MAX_FLIGHT_TICKS = 40;      // 2 s de vol maximum
    private static final double STOP_DISTANCE = 1.5;     // le joueur "colle" en dessous de cette distance
    private static final double MAX_PULL_SPEED = 1.5;    // vitesse maximale du joueur tiré

    private Vec3d localOffset = Vec3d.ZERO;   // point d'impact relatif à l'entité touchée (serveur)
    private float maxLength = 32f;
    private float pullSpeed = 0.4f;
    private int flightTicks;

    public TongueGrappleEntity(EntityType<? extends TongueGrappleEntity> type, World world) {
        super(type, world);
        this.noClip = false;
    }

    // Constructeur de tir (serveur)
    public TongueGrappleEntity(World world, LivingEntity owner, float pullSpeed, float maxLength) {
        this(ModEntities.GRAPPLE_HOOK, world);
        this.pullSpeed = pullSpeed;
        this.maxLength = maxLength;
        this.setOwner(owner);

        Vec3d look = owner.getRotationVec(1.0F);
        this.setPosition(owner.getEyePos().add(look.multiply(0.5)));
        this.setVelocity(look.x, look.y, look.z, LAUNCH_SPEED, 0.0F);
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(STATE, (byte) State.FLYING.ordinal());
        this.dataTracker.startTracking(TARGET_ID, -1);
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
                if (server) pullOwner(owner);
            }
            case STUCK_ENTITY -> {
                if (!server) return;   // le client reçoit la position du tracker
                Entity target = getAttachedEntity();
                if (target == null || !target.isAlive()) {
                    this.discard();
                    return;
                }
                this.setPosition(target.getPos().add(localOffset));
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
        this.setPosition(hit.getPos());
        this.setVelocity(Vec3d.ZERO);
        setState(State.STUCK_BLOCK);
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        super.onEntityHit(hit);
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

    // Le grappin ne survit pas à un redémarrage : rien à sauvegarder
    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) { }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) { }
}