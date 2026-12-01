package com.olivier.qcorigins.client;

import com.olivier.qcorigins.grapple.TongueGrappleEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public class TongueGrappleRenderer extends EntityRenderer<TongueGrappleEntity> {

    // Texture provisoire (celle du flotteur de pêche). Remplace-la par la tienne :
    // assets/<mod_id>/textures/entity/tongue_hook.png
    private static final Identifier TEXTURE = new Identifier("textures/entity/fishing_hook.png");
    private static final RenderLayer LAYER = RenderLayer.getEntityCutout(TEXTURE);

    // Couleur de la corde (R, G, B)
    private static final int ROPE_R = 200;
    private static final int ROPE_G = 60;
    private static final int ROPE_B = 90;

    public TongueGrappleRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(TongueGrappleEntity hook, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider buffers, int light) {
        Entity owner = hook.getOwner();
        if (owner == null) return;

        // ---- 1. Le crochet : un sprite face à la caméra ----
        matrices.push(); // Ajoute une
        matrices.scale(0.5F, 0.5F, 0.5F);
        matrices.multiply(this.dispatcher.getRotation());
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F));



        MatrixStack.Entry entry = matrices.peek();
        Matrix4f pos = entry.getPositionMatrix();
        Matrix3f normal = entry.getNormalMatrix();
        VertexConsumer sprite = buffers.getBuffer(LAYER);
        spriteVertex(sprite, pos, normal, light, 0.0F, 0, 0, 1);
        spriteVertex(sprite, pos, normal, light, 1.0F, 0, 1, 1);
        spriteVertex(sprite, pos, normal, light, 1.0F, 1, 1, 0);
        spriteVertex(sprite, pos, normal, light, 0.0F, 1, 0, 0);
        matrices.pop();

        // ---- 2. La corde : de la bouche du joueur jusqu'au crochet ----
        Vec3d hookPos = hook.getLerpedPos(tickDelta);
        Vec3d start = mouthPosition(owner, tickDelta);
        Vec3d delta = start.subtract(hookPos);   // la matrice est déjà centrée sur le crochet

        VertexConsumer line = buffers.getBuffer(RenderLayer.getLineStrip());
        MatrixStack.Entry lineEntry = matrices.peek();

        float length = (float) delta.length();
        if (length < 0.001F) return;
        float nx = (float) delta.x / length;
        float ny = (float) delta.y / length;
        float nz = (float) delta.z / length;

        line.vertex(lineEntry.getPositionMatrix(), 0.0F, 0.0F, 0.0F)
            .color(ROPE_R, ROPE_G, ROPE_B, 255)
            .normal(lineEntry.getNormalMatrix(), nx, ny, nz).next();
        line.vertex(lineEntry.getPositionMatrix(), (float) delta.x, (float) delta.y, (float) delta.z)
            .color(ROPE_R, ROPE_G, ROPE_B, 255)
            .normal(lineEntry.getNormalMatrix(), nx, ny, nz).next();

        super.render(hook, yaw, tickDelta, matrices, buffers, light);
    }

    /** Point de départ de la corde : devant le visage du propriétaire, légèrement sous les yeux. */
    private static Vec3d mouthPosition(Entity owner, float tickDelta) {
        Vec3d base = owner.getLerpedPos(tickDelta);
        Vec3d eyes = base.add(0, owner.getStandingEyeHeight() - 0.15, 0);
        return eyes.add(owner.getRotationVec(tickDelta).multiply(0.4));
    }

    private static void spriteVertex(VertexConsumer buffer, Matrix4f pos, Matrix3f normal,
                                     int light, float x, int y, int u, int v) {
        buffer.vertex(pos, x - 0.5F, y - 0.5F, 0.0F)
            .color(255, 255, 255, 255)
            .texture(u, v)
            .overlay(OverlayTexture.DEFAULT_UV)
            .light(light)
            .normal(normal, 0.0F, 1.0F, 0.0F)
            .next();
    }

    @Override
    public Identifier getTexture(TongueGrappleEntity entity) {
        return TEXTURE;
    }
}