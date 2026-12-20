package com.olivier.qcorigins.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.olivier.qcorigins.QuoicouOrigins;
import com.olivier.qcorigins.entities.ModEntities;
import com.olivier.qcorigins.grapple.TongueGrappleEntity;
import com.olivier.qcorigins.grapple.TongueGrappleNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.SwordItem;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import org.lwjgl.glfw.GLFW;

import java.util.*;

public class FrogHandsOverlay {

    private static final Identifier TEX = new Identifier(QuoicouOrigins.MOD_ID, "textures/gui/frog_hand.png");
    private static final int TEX_U = 0;        // position du dessin dans le fichier
    private static final int TEX_V = 0;
    private static final int REGION_W = 24;    // taille du dessin
    private static final int REGION_H = 24;

    private static final int HAND_COUNT = 4;
    private static final float MIN_SLASH_SPEED = 5f;  // px par frame pour qu'un geste compte comme coup
    private static final float MIN_FLING_SPEED = 4f;  // vitesse minimale pour "jeter" une main
    private static final float EDGE_MARGIN = 8f;      // une main si près du bord est évacuée

    // Taille totale du fichier PNG
    private static final int FILE_W = 256;
    private static final int FILE_H = 256;

    private static final int[][] COLORS = {
        { 86, 171,  93},
        { 80, 115,  81},
        { 81,  76,  57},
        {109, 198, 155},
        {192, 199, 118},
        { 49, 152,  52},
        {172, 165, 126},
        { 31,  71,  29}
    };

    /**
     * Classe représentant les mains de grenouilles qui apparaissent sur l'écran
     */
    private static class Hand {
        // Taille affichée, en unités GUI (grandit avec l'échelle de l'interface)
        static final int HAND_SIZE = 24;
        static final float HIT_RADIUS = HAND_SIZE * 0.5f;
        static final int HITS_TO_KILL = 2;
        static final float HIT_COOLDOWN = 30f;

        float x, y, vx, vy, angle, spin, alpha = 1f;
        float grabDx, grabDy;
        boolean grabbed, flying, slashed;
        int hits;
        float hitCooldown;
        float shake;

        float r, g ,b;

        UUID owner;

        float cx() { return x + HAND_SIZE / 2f; }
        float cy() { return y + HAND_SIZE / 2f; }
    }

    /**
     * Classe Record utilisée pour garder les points utilisés dans le dessin de la trainée de l'épée
     */
    private record TrailPoint(float x, float y, long lifeTime) {
        static final long LIFETIME = 300 * 1_000_000;
        static final float MAX_WIDTH = 5f;
        private static final int MAX_POINTS = 64;
    }


    private final MinecraftClient client;
    private final int screenW, screenH;
    private final List<Hand> hands = new ArrayList<>();
    private final Random rng = new Random();
    private final Set<UUID> knownOwners = new HashSet<>();
    private final List<TrailPoint> trail = new ArrayList<>(TrailPoint.MAX_POINTS);
    private final Map<UUID, int[]> ownerColors = new HashMap<>();
    private final int left, top;


    private boolean firstFrame = true;
    private float lastMx, lastMy;
    private long lastNanos = System.nanoTime();
    private int frame;


    private FrogHandsOverlay(MinecraftClient client, int w, int h) {
        this.client = client;
        this.screenW = w;
        this.screenH = h;
        this.left = (w - 176) / 2;
        this.top = (h - 166) / 2;
        for (UUID owner : hookOwners(client)) spawnHands(owner);
    }


    // ---------- Enregistrement ----------
    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof InventoryScreen)) return;
            if (!isHooked(client)) return;

            FrogHandsOverlay overlay = new FrogHandsOverlay(client, w, h);
            ScreenEvents.afterRender(screen).register((s, ctx, mx, my, delta) -> overlay.render(ctx, mx, my));

            // Un clic sur une main ne doit pas atteindre l'inventaire
            ScreenMouseEvents.allowMouseClick(screen).register((s, mx, my, button) -> !overlay.onClick(mx, my, button));
        });
    }

    // ---------- Entrées ----------
    private boolean holdingSword() {
        return client.player != null
            && client.player.currentScreenHandler.getCursorStack().getItem() instanceof SwordItem;
    }

    /** Retourne true si le clic a été consommé par une main. */
    private boolean onClick(double mx, double my, int button) {
        if (button != 0 || holdingSword()) return false;

        for (int i = hands.size() - 1; i >= 0; i--) {     // la plus haute d'abord
            Hand h = hands.get(i);
            if (h.slashed || h.flying) continue;
            if (Math.hypot(mx - h.cx(), my - h.cy()) <= Hand.HIT_RADIUS) {
                h.grabbed = true;
                h.grabDx = (float) mx - h.cx();
                h.grabDy = (float) my - h.cy();
                hands.remove(i);
                hands.add(h);                              // passe au premier plan
                return true;
            }
        }
        return false;
    }

    // ---------- Mise à jour + rendu ----------
    private void render(DrawContext ctx, int mx, int my) {
        long now = System.nanoTime();
        float dt = Math.min((now - lastNanos) / 1e9f, 0.05f) * 60f;   // 1.0 = une frame à 60 FPS
        lastNanos = now;

        // Évite une "vitesse" énorme à la première frame
        if (firstFrame) {
            lastMx = mx;
            lastMy = my;
            firstFrame = false;
        }

        // Un joueur c'est détaché
        if (++frame % 10 == 0) {
            Set<UUID> current = hookOwners(client);

            // Tireur détaché de lui-même : ses mains disparaissent
            hands.removeIf(h -> !current.contains(h.owner));
            knownOwners.retainAll(current);

            // Nouveau tireur accroché pendant que l'inventaire est ouvert
            for (UUID owner : current) {
                if (!knownOwners.contains(owner)) spawnHands(owner);
            }
        }

        boolean down = GLFW.glfwGetMouseButton(client.getWindow().getHandle(),
            GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        float dx = mx - lastMx, dy = my - lastMy;
        float speed = (float) Math.hypot(dx, dy);

        boolean holdingSword = holdingSword();

        trail.removeIf(point -> (now  - point.lifeTime()) > TrailPoint.LIFETIME);

        if (holdingSword) {
            if (speed >= 1f) {
                trail.add(new TrailPoint(mx, my, now));
                if (trail.size() > TrailPoint.MAX_POINTS) trail.remove(0);
            }
        } else {
            trail.clear();
        }

        Iterator<Hand> it = hands.iterator();
        while (it.hasNext()) {
            Hand h = it.next();

            if (h.slashed) {                               // animation de coupe
                h.alpha -= 0.07f * dt;
                h.y += 1.5f * dt;
                if (h.alpha <= 0) {
                    it.remove();
                    onHandRemoved(h.owner);
                }
                continue;
            }

            // Coup d'épée : le segment parcouru par le curseur touche la main
            if (h.hitCooldown > 0) h.hitCooldown -= dt;
            if (h.shake > 0) h.shake = Math.max(0, h.shake - 0.05f * dt);

            // Coup d'épée : le segment parcouru par le curseur touche la main
            if (holdingSword && speed >= MIN_SLASH_SPEED && h.hitCooldown <= 0
                && segmentDistance(h.cx(), h.cy(), lastMx, lastMy, mx, my) <= Hand.HIT_RADIUS) {
                h.hits++;
                h.hitCooldown = Hand.HIT_COOLDOWN;
                PacketByteBuf hit = PacketByteBufs.create();
                hit.writeUuid(h.owner);
                ClientPlayNetworking.send(TongueGrappleNetworking.HAND_HIT_ID, hit);
                client.getSoundManager().play(
                    PositionedSoundInstance.master(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f));

                if (h.hits >= Hand.HITS_TO_KILL) {
                    h.slashed = true;
                    h.grabbed = false;
                    h.flying = false;
                    continue;
                }
                h.shake = 1f;   // premier coup : la main tremble et rougit, mais reste
            }

            if (h.grabbed) {
                if (down) {
                    h.x = mx - h.grabDx - Hand.HAND_SIZE / 2f;
                    h.y = my - h.grabDy - Hand.HAND_SIZE / 2f;
                } else {                                   // relâchée
                    h.grabbed = false;
                    if (speed >= MIN_FLING_SPEED) {        // lancée : elle continue sa course
                        h.flying = true;
                        h.vx = dx;
                        h.vy = dy;
                        h.spin = (rng.nextFloat() - 0.5f) * 20f;
                    }
                }
            } else if (h.flying) {
                h.x += h.vx * dt;
                h.y += h.vy * dt;
                h.angle += h.spin * dt;
            }

            // Hors de l'écran (ou lâchée contre le bord) : la main est chassée
            if (!h.grabbed && (h.cx() < EDGE_MARGIN || h.cy() < EDGE_MARGIN
                || h.cx() > screenW - EDGE_MARGIN || h.cy() > screenH - EDGE_MARGIN)) {
                client.getSoundManager().play(
                    PositionedSoundInstance.master(SoundEvents.ENTITY_FROG_TONGUE, 1.0f));
                it.remove();
                onHandRemoved(h.owner);
            }
        }

        lastMx = mx;
        lastMy = my;

        draw(ctx);
        drawTrail(ctx);
    }

    private void draw(DrawContext ctx) {
        MatrixStack m = ctx.getMatrices();
        for (Hand h : hands) {
            m.push();
            float shakeX = h.shake * 3f * (float) Math.sin(System.nanoTime() / 2.0e7);
            m.translate(h.cx() + shakeX, h.cy(), 400);        // au-dessus de l'inventaire et des infobulles
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(h.angle));
            float boost = h.slashed ? 1f + (1f - h.alpha) * 0.5f : 1f;
            m.scale(boost, boost, 1f);

            RenderSystem.enableBlend();

            float r = h.r, g = h.g, b = h.b;
            if (h.hits > 0) {
                r = Math.min(1f, r * 1.1f);
                g = g * 0.55f;
                b = b * 0.55f;
            }


            ctx.setShaderColor(r, g, b, h.alpha);
            ctx.drawTexture(TEX, -Hand.HAND_SIZE / 2, -Hand.HAND_SIZE / 2, Hand.HAND_SIZE, Hand.HAND_SIZE,
                TEX_U, TEX_V, REGION_W, REGION_H, FILE_W, FILE_H);
            ctx.setShaderColor(1f, 1f, 1f, 1f);

            m.pop();
        }
    }

    private void drawTrail(DrawContext ctx) {
        if (trail.size() < 2) return;
        long nowMs = System.nanoTime();
        MatrixStack m = ctx.getMatrices();

        for (int i = 1; i < trail.size(); i++) {
            TrailPoint a = trail.get(i - 1);
            TrailPoint b = trail.get(i);

            // 1 = point tout frais, 0 = prêt à disparaître
            float life = 1f - (nowMs - b.lifeTime()) / (float) TrailPoint.LIFETIME;
            if (life <= 0f) continue;

            float dx = b.x() - a.x(), dy = b.y() - a.y();
            float len = (float) Math.hypot(dx, dy);
            if (len < 0.01f) continue;
            float angle = (float) Math.atan2(dy, dx);

            float w = TrailPoint.MAX_WIDTH * life;                 // s'affine en vieillissant
            int alpha = (int) (255 * life);

            m.push();
            m.translate(a.x(), a.y(), 450);               // au-dessus des mains
            m.multiply(RotationAxis.POSITIVE_Z.rotation(angle));
            // Halo bleuté, puis cœur blanc
            ctx.fill(0, (int) (-w), (int) Math.ceil(len), (int) Math.ceil(w),
                (alpha / 3 << 24) | 0x66CCFF);
            ctx.fill(0, (int) (-w / 2), (int) Math.ceil(len), (int) Math.ceil(w / 2),
                (alpha << 24) | 0xFFFFFF);
            m.pop();
        }
    }

    /** Distance entre le point (px,py) et le segment (ax,ay)-(bx,by). */
    private static float segmentDistance(float px, float py, float ax, float ay, float bx, float by) {
        float abx = bx - ax, aby = by - ay;
        float len2 = abx * abx + aby * aby;
        float t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * abx + (py - ay) * aby) / len2));
        return (float) Math.hypot(px - (ax + t * abx), py - (ay + t * aby));
    }

    static Set<UUID> hookOwners(MinecraftClient client) {
        Set<UUID> owners = new HashSet<>();
        if (client.player == null || client.world == null) return owners;
        Box box = client.player.getBoundingBox().expand(128);
        for (TongueGrappleEntity h : client.world.getEntitiesByType(ModEntities.GRAPPLE_HOOK, box,
            e -> e.isAlive()
                && e.getState() == TongueGrappleEntity.State.STUCK_ENTITY
                && e.getAttachedEntity() == client.player
                && e.getOwner() != null)) {
            owners.add(h.getOwner().getUuid());
        }
        return owners;
    }

    static boolean isHooked(MinecraftClient client) {
        return !hookOwners(client).isEmpty();
    }

    private void spawnHands(UUID owner) {
        knownOwners.add(owner);
        int maxX = Math.max(1, 176 - Hand.HAND_SIZE);
        int maxY = Math.max(1, 166 - Hand.HAND_SIZE);

        int[] c = colorFor(owner);
        float r = c[0] / 255f;
        float g = c[1] / 255f;
        float b = c[2] / 255f;

        for (int i = 0; i < HAND_COUNT; i++) {
            Hand hand = new Hand();
            hand.owner = owner;
            hand.x = left + rng.nextInt(maxX);
            hand.y = top + rng.nextInt(maxY);
            hand.angle = rng.nextFloat() * 60f - 30f;
            hand.r = r;
            hand.g = g;
            hand.b = b;
            hands.add(hand);
        }
    }

    private int[] colorFor(UUID owner) {
        int[] existing = ownerColors.get(owner);
        if (existing != null) return existing;

        // Couleurs de la palette pas encore attribuées
        List<int[]> free = new ArrayList<>();
        for (int[] c : COLORS) {
            if (!ownerColors.containsValue(c)) free.add(c);
        }

        int[] color;
        if (!free.isEmpty()) {
            color = free.get(rng.nextInt(free.size()));
        } else {
            color = COLORS[rng.nextInt(COLORS.length)];   // plus de 8 tireurs : doublons inévitables
        }
        ownerColors.put(owner, color);
        return color;
    }

    /** Appelée juste après le retrait d'une main de la liste. */
    private void onHandRemoved(UUID owner) {
        boolean remaining = false;
        for (Hand h : hands) {
            if (h.owner.equals(owner)) { remaining = true; break; }
        }
        if (remaining) return;

        knownOwners.remove(owner);
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeUuid(owner);
        ClientPlayNetworking.send(TongueGrappleNetworking.RELEASE_ID, buf);
    }
}