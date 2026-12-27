package vexora.modules;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.client.gui.screen.ChatScreen;
import vexora.VexoraClient;
import vexora.core.Category;
import vexora.core.Module;
import vexora.core.Setting;
import vexora.ui.Ui;
import vexora.ui.theme.Theme;

/** Target HUD for living entities currently under the crosshair. */
public final class TargetHudModule extends Module {
    private final Setting.Mode design = add(new Setting.Mode("Design", "Old", "New"));
    private final Setting.Toggle players = add(new Setting.Toggle("Show Players", true));
    private final Setting.Toggle mobs = add(new Setting.Toggle("Show Mobs", true));
    private final Setting.Slider x = add(new Setting.Slider("X", 600, 0, 2500));
    private final Setting.Slider y = add(new Setting.Slider("Y", 70, 0, 1500));
    private final Setting.Slider scale = add(new Setting.Slider("Size", 1.0, 0.6, 1.8));
    private final Setting.Toggle distance = add(new Setting.Toggle("Show Distance", true));

    private float healthAnim = 1f;
    private float visibility = 0f;
    private LivingEntity lastTarget;
    private long lastTargetSeenAt;
    private double dragX, dragY;
    private boolean dragging;

    public TargetHudModule() { super("Target HUD", Category.HUD, true); }

    @Override
    public void onHudRender(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;

        boolean editor = mc.currentScreen instanceof ChatScreen;
        LivingEntity target = null;
        if (mc.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity living
                && living != mc.player && isAllowed(living)) {
            target = living;
        }
        if (target != null) { lastTarget = target; lastTargetSeenAt = System.currentTimeMillis(); }

        if (editor) {
            // Draw a visible sample while editing, even when no entity is targeted.
            LivingEntity preview = target != null ? target : mc.player;
            drawTarget(ctx, VexoraClient.theme(), preview, (int)x.value, (int)y.value,
                    preview.getHealth() / Math.max(1f, preview.getMaxHealth()), 1f, mc);
            return;
        }

        // Keep the last target visible briefly when the crosshair slips away, then fade out.
        boolean retained = lastTarget != null && System.currentTimeMillis() - lastTargetSeenAt < 1200L;
        float goal = retained ? 1f : 0f;
        visibility += (goal - visibility) * 0.24f;
        if (lastTarget == null || visibility < 0.015f) return;
        float hp = lastTarget.getHealth() / Math.max(1f, lastTarget.getMaxHealth());
        healthAnim += (hp - healthAnim) * 0.18f;
        drawTarget(ctx, VexoraClient.theme(), lastTarget, (int)x.value, (int)y.value, healthAnim, visibility, mc);
        if (target == null && visibility < 0.08f) lastTarget = null;
    }

    private boolean isAllowed(LivingEntity entity) {
        if (entity instanceof PlayerEntity) return players.value;
        return mobs.value;
    }

    private int currentWidth() { return (int)(("Old".equals(design.value) ? 190 : 218) * scale.value); }
    private int currentHeight() { return (int)(("Old".equals(design.value) ? 62 : 76) * scale.value); }

    private void drawTarget(DrawContext ctx, Theme theme, LivingEntity target, int x, int y,
                            float health, float alpha, MinecraftClient mc) {
        float s = (float) scale.value;
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(s, s);
        if ("Old".equals(design.value)) drawSigma(ctx, theme, target, 0, 0, health, 1f, alpha);
        else drawModern(ctx, theme, target, 0, 0, health, 1f, alpha, mc);
        matrices.popMatrix();
    }

    /** Draws a fully custom circular identity badge; no Minecraft skin texture is sampled. */
    private void drawAvatar(DrawContext c, LivingEntity entity, int x, int y, int size, Theme t, float alpha) {
        int cx = x + size / 2, cy = y + size / 2;
        int radius = size / 2;
        int avatarBg = Theme.alpha(Theme.mix(0xFF171B27, t.accent(), 0.22), alpha);
        if ("Old".equals(design.value)) {
            // Old/Sigma identity: rounded-square avatar, not a circular badge.
            Ui.round(c, x, y, size, size, Math.max(5, size / 5), avatarBg);
            Ui.round(c, x + 2, y + 2, size - 4, size - 4, Math.max(4, size / 5 - 2),
                    Theme.alpha(0xFF242A39, alpha));
        } else {
            // New identity: dense circular rasterization to avoid visibly polygonal edges.
            for (int row = -radius; row <= radius; row++) {
                int half = (int)Math.floor(Math.sqrt(Math.max(0, radius * radius - row * row)));
                c.fill(cx - half, cy + row, cx + half + 1, cy + row + 1, avatarBg);
            }
            for (int i = 0; i < 144; i++) {
                double a = Math.PI * 2 * i / 144.0;
                int px = cx + (int)Math.round(Math.cos(a) * (radius - 1));
                int py = cy + (int)Math.round(Math.sin(a) * (radius - 1));
                c.fill(px, py, px + 2, py + 2, Theme.alpha(t.line(), alpha));
            }
        }
        String label = entity.getName().getString().strip();
        String mark = label.isEmpty() ? "?" : label.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
        int tw = Ui.width(mark);
        Ui.text(c, mark, cx - tw / 2, cy - 4, Theme.alpha(t.text(), alpha));
    }

    private void drawSigma(DrawContext c, Theme t, LivingEntity entity, int x, int y,
                           float hp, float s, float alpha) {
        int w = 190, h = 62;
        Ui.panel(c, t, x, y, w, h, Theme.alpha(t.panel(), alpha));
        drawAvatar(c, entity, x + 8, y + 9, 32, t, alpha);
        String name = Ui.trim(entity.getName().getString(), 126);
        Ui.text(c, name, x + 47, y + 10, Theme.alpha(t.text(), alpha));
        String health = String.format(java.util.Locale.ROOT, "%.1f / %.1f",
                Math.max(0, entity.getHealth()), entity.getMaxHealth());
        Ui.text(c, health, x + 47, y + 27, Theme.alpha(t.muted(), alpha));
        Ui.round(c, x + 47, y + 47, w - 56, 7, 4, Theme.alpha(t.line(), alpha));
        Ui.round(c, x + 47, y + 47, Math.max(1, (int)((w - 56) * Math.max(0, Math.min(1, hp)))), 7, 4,
                Theme.alpha(t.accent(), alpha));
    }

    /** Compact Mercury-inspired information card; all geometry and text share one scale transform. */
    private void drawModern(DrawContext c, Theme t, LivingEntity entity, int x, int y,
                            float hp, float s, float alpha, MinecraftClient mc) {
        int w = 218, h = 78;
        Ui.panel(c, t, x, y, w, h, Theme.alpha(t.panel(), alpha));
        drawAvatar(c, entity, x + 9, y + 10, 34, t, alpha);
        Ui.text(c, Ui.trim(entity.getName().getString(), 112), x + 51, y + 9, Theme.alpha(t.text(), alpha));
        Ui.text(c, String.format(java.util.Locale.ROOT, "HP %.1f", Math.max(0, entity.getHealth())),
                x + 51, y + 25, Theme.alpha(t.muted(), alpha));

        int cx = x + 190, cy = y + 25, radius = 12;
        int segments = 120;
        int active = (int)(segments * Math.max(0, Math.min(1, hp)));
        for (int i = 0; i < segments; i++) {
            double a = Math.PI * 2.0 * i / segments - Math.PI / 2.0;
            int px = cx + (int)Math.round(Math.cos(a) * radius);
            int py = cy + (int)Math.round(Math.sin(a) * radius);
            c.fill(px, py, px + 2, py + 2, Theme.alpha(i < active ? t.accent() : t.line(), alpha));
        }
        Ui.text(c, Math.round(Math.max(0, Math.min(1, hp)) * 100) + "%", cx - 9, cy - 3,
                Theme.alpha(t.text(), alpha));

        if (entity instanceof PlayerEntity player) {
            // Main-hand and off-hand item icons use Minecraft's native item renderer.
            c.drawItem(player.getMainHandStack(), x + 10, y + 54);
            c.drawItem(player.getOffHandStack(), x + 30, y + 54);
            net.minecraft.entity.EquipmentSlot[] slots = {
                    net.minecraft.entity.EquipmentSlot.HEAD, net.minecraft.entity.EquipmentSlot.CHEST,
                    net.minecraft.entity.EquipmentSlot.LEGS, net.minecraft.entity.EquipmentSlot.FEET
            };
            for (int i = 0; i < slots.length; i++) {
                var stack = player.getEquippedStack(slots[i]);
                if (!stack.isEmpty()) c.drawItem(stack, x + 66 + i * 19, y + 54);
            }
        }
        if (distance.value && mc.player != null) {
            String d = String.format(java.util.Locale.ROOT, "%.1fm", mc.player.distanceTo(entity));
            Ui.text(c, d, x + 174, y + 61, Theme.alpha(t.muted(), alpha));
        }
    }

    public boolean editorScroll(double mx, double my, double amount) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof ChatScreen)) return false;
        int w=currentWidth(), h=currentHeight();
        if(mx<x.value || mx>x.value+w || my<y.value || my>y.value+h) return false;
        scale.set(scale.value + (amount > 0 ? 0.05 : -0.05));
        return true;
    }

    public boolean editorClick(double mx, double my) {
        int w=currentWidth(), h=currentHeight();
        if(mx>=x.value && mx<=x.value+w && my>=y.value && my<=y.value+h){
            dragging=true; dragX=mx-x.value; dragY=my-y.value; return true;
        }
        return false;
    }
    public boolean isEditorDragging(){return dragging;}
    public void editorDrag(double mx,double my){if(dragging){x.set(mx-dragX);y.set(my-dragY);}}
    public void editorRelease(){dragging=false;}
}
