package com.olivier.qcorigins.client;

import com.olivier.qcorigins.grapple.TongueGrappleEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public class TongueGrappleRenderer extends EntityRenderer<TongueGrappleEntity> {

    // Texture provisoire (celle du flotteur de pêche). Remplace-la par la tienne :
    // assets/<mod_id>/textures/entity/tongue_hook.png
    private static final Identifier TEXTURE = new Identifier("textures/entity/fishing_hook.png");
    private static final RenderLayer LAYER = RenderLayer.getEntityCutout(TEXTURE);

    // Texture provisoire (un aplat rose vanilla). Remplace-la par la tienne :
    // assets/<mod_id>/textures/entity/tongue.png (16x16 suffit)
    private static final Identifier TONGUE_TEXTURE = new Identifier("textures/block/pink_concrete.png");
    private static final RenderLayer TONGUE_LAYER = RenderLayer.getEntityCutoutNoCull(TONGUE_TEXTURE);

    private static final float WIDTH_MOUTH = 0.08F;   // demi-largeur côté joueur
    private static final float WIDTH_TIP = 0.05F;     // demi-largeur côté crochet
    private static final double MOUTH_FORWARD = 0.28;   // distance devant le centre de la tête
    private static final double MOUTH_DOWN = 0.12;

    public TongueGrappleRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(TongueGrappleEntity hook, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider buffers, int light) {
        Entity owner = hook.getOwner();
        if (owner == null) return;

        // ---- 1. Le crochet : un sprite face à la caméra ----


        // ---- 2. La corde : de la bouche du joueur jusqu'au crochet ----
        Vec3d hookPos = hook.getLerpedPos(tickDelta);
        Vec3d start = mouthPosition(owner, tickDelta);
        Vec3d delta = start.subtract(hookPos);   // la matrice est déjà centrée sur le crochet

        float length = (float) delta.length();
        if (length < 0.001F) return;

        VertexConsumer tongue = buffers.getBuffer(TONGUE_LAYER);
        drawTongue(matrices.peek(), tongue, delta, WIDTH_TIP, WIDTH_MOUTH, light, hook.getSizeScale());
        super.render(hook, yaw, tickDelta, matrices, buffers, light);
    }

    private static Vec3d mouthPosition(Entity owner, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();

        boolean firstPersonSelf = owner == client.player
            && client.options.getPerspective().isFirstPerson();

        if (firstPersonSelf) {
            Vec3d eyes = owner.getLerpedPos(tickDelta).add(0, owner.getStandingEyeHeight(), 0);
            float pitch = owner.getPitch(tickDelta);
            float yaw = owner.getYaw(tickDelta);
            Vec3d forward = Vec3d.fromPolar(pitch, yaw);
            Vec3d up = Vec3d.fromPolar(pitch - 90.0F, yaw);   // "haut" de l'écran
            return eyes.add(forward.multiply(0.6)).subtract(up.multiply(0.55));
        }

        // ---- Vue externe : la bouche suit la tête (yaw de tête + inclinaison) ----
        // Hauteur des yeux selon la pose (accroupi, nage...)
        double eyeHeight = owner.getEyeHeight(owner.getPose());
        Vec3d eyes = owner.getLerpedPos(tickDelta).add(0, eyeHeight, 0);

        float pitch = owner.getPitch(tickDelta);
        float yaw = owner instanceof LivingEntity living
            ? MathHelper.lerpAngleDegrees(tickDelta, living.prevHeadYaw, living.headYaw)
            : owner.getYaw(tickDelta);

        Vec3d forward = Vec3d.fromPolar(pitch, yaw);
        Vec3d up = Vec3d.fromPolar(pitch - 90.0F, yaw);       // "haut" de la tête

        // Devant le visage, sous les yeux, dans le repère de la tête
        return eyes.add(forward.multiply(MOUTH_FORWARD)).subtract(up.multiply(MOUTH_DOWN));
    }

    private static final float[][] CORNERS = { {-1, -0.33f}, {1, -0.33f}, {1, 0.33f}, {-1, 0.33f} };

    /**
     * Prisme à 4 faces entre l'origine (le crochet) et 'delta' (la bouche).
     * wTip = demi-largeur au crochet, wMouth = demi-largeur à la bouche.
     */
    private static void drawTongue(MatrixStack.Entry entry, VertexConsumer vc, Vec3d delta,
                                   float wTip, float wMouth, int light, float sizeScale) {
        // La taille ne modifie que la section, jamais la longueur
        wTip *= sizeScale;
        wMouth *= sizeScale;

        Vec3d dir = delta.normalize();
        Vec3d ref = Math.abs(dir.y) > 0.99 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
        Vec3d u = dir.crossProduct(ref).normalize();
        Vec3d v = dir.crossProduct(u).normalize();

        float tiling = (float) delta.length() * 2.0F;

        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;

            Vec3d offI = u.multiply(CORNERS[i][0]).add(v.multiply(CORNERS[i][1]));
            Vec3d offJ = u.multiply(CORNERS[j][0]).add(v.multiply(CORNERS[j][1]));
            Vec3d normal = offI.add(offJ).normalize();

            Vec3d tipI = offI.multiply(wTip);
            Vec3d tipJ = offJ.multiply(wTip);
            Vec3d mouthI = delta.add(offI.multiply(wMouth));
            Vec3d mouthJ = delta.add(offJ.multiply(wMouth));

            vertex(entry, vc, tipI,   0, 0, normal, light);
            vertex(entry, vc, tipJ,   1, 0, normal, light);
            vertex(entry, vc, mouthJ, 1, tiling, normal, light);
            vertex(entry, vc, mouthI, 0, tiling, normal, light);
        }

        Vec3d capNormal = dir.multiply(-1);
        Vec3d[] tip = new Vec3d[4];
        for (int i = 0; i < 4; i++) {
            tip[i] = u.multiply(CORNERS[i][0]).add(v.multiply(CORNERS[i][1])).multiply(wTip);
        }
        vertex(entry, vc, tip[0], 0, 0, capNormal, light);
        vertex(entry, vc, tip[1], 1, 0, capNormal, light);
        vertex(entry, vc, tip[2], 1, 1, capNormal, light);
        vertex(entry, vc, tip[3], 0, 1, capNormal, light);
    }

    private static void vertex(MatrixStack.Entry entry, VertexConsumer vc, Vec3d p,
                               float u, float v, Vec3d n, int light) {
        vc.vertex(entry.getPositionMatrix(), (float) p.x, (float) p.y, (float) p.z)
            .color(255, 255, 255, 255)
            .texture(u, v)
            .overlay(OverlayTexture.DEFAULT_UV)
            .light(light)
            .normal(entry.getNormalMatrix(), (float) n.x, (float) n.y, (float) n.z)
            .next();
    }

    @Override
    public Identifier getTexture(TongueGrappleEntity entity) {
        return TEXTURE;
    }
}