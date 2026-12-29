
package dev.rpghud;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

public class RpgHud implements ClientModInitializer {

    // Paleta medieval refinada
    private static final int BACKGROUND = 0xD9100E0B;
    private static final int PANEL = 0xC91C1812;
    private static final int BORDER = 0xFF725638;
    private static final int GOLD = 0xFFD0AA68;
    private static final int TEXT = 0xFFF0E6D2;
    private static final int MUTED = 0xFFB5A58C;

    private static final double TARGET_RANGE = 24;
    private static boolean enabled = true;

    @Override
    public void onInitializeClient() {
        KeyMapping toggle = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(
                        "key.rpghud.toggle",
                        InputConstants.KEY_H,
                        KeyMapping.Category.MISC
                )
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggle.consumeClick()) {
                enabled = !enabled;
            }
        });

        for (Identifier id : new Identifier[] {
                VanillaHudElements.HEALTH_BAR,
                VanillaHudElements.ARMOR_BAR,
                VanillaHudElements.FOOD_BAR,
                VanillaHudElements.MOB_EFFECTS
        }) {
            HudElementRegistry.replaceElement(id, original -> graphics -> {
                if (!enabled) {
                    original.extractRenderState(graphics);
                }
            });
        }

        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("rpghud", "hud"),
                RpgHud::draw
        );
    }

    private static void draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;

        if (!enabled || player == null || mc.level == null
                || player.isSpectator()) {
            return;
        }

        drawStatus(g, mc, player);
        drawEquipment(g, mc, player);
        drawTarget(g, mc, player);
        drawEffects(g, mc, player);
    }

    // PAINEL DO JOGADOR
    private static void drawStatus(
            GuiGraphicsExtractor g, Minecraft mc, LocalPlayer p) {

        frame(g, 2, 2, 140, 46);

        // Retrato
        g.fill(4, 4, 36, 36, BORDER);
        g.fill(5, 5, 35, 35, BACKGROUND);
        portrait(g, p, 6, 6, 34, 34);

        // Vida
        float hp = p.getHealth() + p.getAbsorptionAmount();

        bar(g, mc, 39, 5, 99,
                hp, p.getMaxHealth(), 0xFF9F3430);

        // Fome
        bar(g, mc, 39, 17, 82,
                p.getFoodData().getFoodLevel(),
                20, 0xFF829B4F);

        // Oxigênio
        if (p.getAirSupply() < p.getMaxAirSupply()) {
            bar(g, mc, 39, 29, 82,
                    Math.max(0, p.getAirSupply()),
                    p.getMaxAirSupply(), 0xFF478CB5);
        }

        // Horário do mundo
        long ticks = mc.level.getDefaultClockTime() % 24000;
        long hour = (ticks / 1000 + 6) % 24;
        long minute = ticks % 1000 * 60 / 1000;

        g.text(mc.font,
                String.format("%02d:%02d", hour, minute),
                7, 37, GOLD);

        g.text(mc.font,
                "NÍVEL " + p.experienceLevel,
                83, 37, TEXT);
    }

    // EQUIPAMENTOS
    private static void drawEquipment(
            GuiGraphicsExtractor g, Minecraft mc, LocalPlayer p) {

        int y = 50;

        EquipmentSlot[] slots = {
                EquipmentSlot.HEAD,
                EquipmentSlot.CHEST,
                EquipmentSlot.LEGS,
                EquipmentSlot.FEET,
                EquipmentSlot.MAINHAND
        };

        for (EquipmentSlot slot : slots) {
            ItemStack stack = p.getItemBySlot(slot);

            if (stack.isEmpty() || !stack.isDamageableItem()) {
                continue;
            }

            int max = stack.getMaxDamage();
            int left = max - stack.getDamageValue();

            int color = left * 4 < max
                    ? 0xFFFF5555
                    : left * 2 < max
                    ? 0xFFE3B95F
                    : TEXT;

            row(g, mc, stack, left + "/" + max, y, color);
            y += 18;
        }

        // Contagem de tochas
        int torches = 0;

        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack stack = p.getInventory().getItem(i);

            if (stack.is(Items.TORCH)) {
                torches += stack.getCount();
            }
        }

        if (torches > 0) {
            row(g, mc, new ItemStack(Items.TORCH),
                    "x " + torches, y, GOLD);
        }

        // Indicador de armadura
        if (p.getArmorValue() > 0) {
            int x = g.guiWidth() / 2 - 91;
            int by = g.guiHeight() - 52;

            frame(g, x, by, 36, 19);

            g.item(new ItemStack(Items.IRON_CHESTPLATE),
                    x + 1, by + 1);

            g.text(mc.font,
                    String.valueOf(p.getArmorValue()),
                    x + 19, by + 5, GOLD);
        }
    }

    private static void row(
            GuiGraphicsExtractor g,
            Minecraft mc,
            ItemStack stack,
            String value,
            int y,
            int color) {

        // Painel compacto com detalhe lateral
        g.fill(2, y, 69, y + 17, BACKGROUND);
        g.fill(2, y, 3, y + 17, BORDER);
        g.fill(3, y, 68, y + 1, BORDER);

        g.item(stack, 5, y);
        g.text(mc.font, value, 25, y + 5, color);
    }

    // ALVO
    private static void drawTarget(
            GuiGraphicsExtractor g, Minecraft mc, LocalPlayer p) {

        LivingEntity target = findTarget(mc, p);

        if (target == null) {
            return;
        }

        int x = g.guiWidth() / 2 - 80;

        frame(g, x, 26, 150, 35);

        // Retrato do alvo
        g.fill(x + 3, 29, x + 35, 59, BORDER);
        g.fill(x + 4, 30, x + 34, 58, BACKGROUND);

        portrait(g, target, x + 5, 31, x + 33, 57);

        // Nome
        g.text(mc.font,
                target.getDisplayName(),
                x + 40, 31, TEXT);

        // Vida
        bar(g, mc, x + 40, 44, 105,
                target.getHealth(),
                target.getMaxHealth(),
                0xFF9F3430);
    }

    private static LivingEntity findTarget(
            Minecraft mc, LocalPlayer p) {

        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(
                p.getViewVector(1).scale(TARGET_RANGE)
        );

        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;

        for (LivingEntity e : mc.level.getEntitiesOfClass(
                LivingEntity.class,
                p.getBoundingBox().inflate(TARGET_RANGE),
                e -> e != p && e.isAlive() && !e.isInvisible())) {

            var hit = e.getBoundingBox()
                    .inflate(0.2)
                    .clip(eye, end);

            if (hit.isEmpty() || !p.hasLineOfSight(e)) {
                continue;
            }

            double distance = eye.distanceToSqr(hit.get());

            if (distance < bestDistance) {
                best = e;
                bestDistance = distance;
            }
        }

        return best;
    }

    // EFEITOS
    private static void drawEffects(
            GuiGraphicsExtractor g, Minecraft mc, LocalPlayer p) {

        int x = g.guiWidth() - 30;

        for (MobEffectInstance effect : p.getActiveEffects()) {

            // Painel discreto
            g.fill(x, 2, x + 28, 34, BACKGROUND);
            g.fill(x, 2, x + 28, 3, BORDER);
            g.fill(x, 2, x + 1, 34, GOLD);

            g.blitSprite(
                    GuiPipeline.TEXTURED,
                    Hud.getMobEffectSprite(effect.getEffect()),
                    x + 5, 4, 18, 18
            );

            int seconds = effect.getDuration() / 20;

            String time = effect.isInfiniteDuration()
                    ? "∞"
                    : String.format("%d:%02d",
                            seconds / 60, seconds % 60);

            g.centeredText(mc.font,
                    time, x + 14, 24, TEXT);

            x -= 30;
        }
    }

    // MOLDURA FINA REUTILIZÁVEL
    private static void frame(
            GuiGraphicsExtractor g,
            int x, int y, int width, int height) {

        g.fill(x, y, x + width, y + height, BORDER);

        g.fill(x + 1, y + 1,
                x + width - 1, y + height - 1, BACKGROUND);

        g.fill(x + 2, y + 2,
                x + width - 2, y + height - 2, PANEL);

        // Detalhe dourado superior
        g.fill(x + 4, y + 1,
                x + width - 4, y + 2, GOLD);

        // Cantos discretos
        g.fill(x + 2, y + 2, x + 4, y + 3, GOLD);
        g.fill(x + width - 4, y + 2,
                x + width - 2, y + 3, GOLD);
    }

    private static void portrait(
            GuiGraphicsExtractor g,
            LivingEntity e,
            int x0, int y0, int x1, int y1) {

        float biggest = Math.max(
                e.getBbHeight(),
                e.getBbWidth() * 1.4f
        );

        int size = Math.max(
                1,
                Math.round((y1 - y0) * 0.8f / biggest)
        );

        EntityPortraitWidget.extractEntityInInventoryFollowsMouse(
                g, x0, y0, x1, y1, size, 0.0625f, e
        );
    }

    // BARRAS DE STATUS
    private static void bar(
            GuiGraphicsExtractor g,
            Minecraft mc,
            int x, int y,
            int width,
            float value,
            float max,
            int color) {

        int height = 9;

        float percentage = max <= 0
                ? 0
                : Math.clamp(value / max, 0f, 1f);

        int filled = Math.round((width - 2) * percentage);

        // Fundo
        g.fill(x, y, x + width, y + height, BORDER);
        g.fill(x + 1, y + 1,
                x + width - 1, y + height - 1, BACKGROUND);

        // Preenchimento
        if (filled > 0) {
            g.fill(x + 1, y + 1,
                    x + 1 + filled, y + height - 1, color);
        }

        // Valor centralizado
        String text = (int) Math.ceil(value)
                + "/" + (int) Math.ceil(max);

        g.centeredText(mc.font,
                text, x + width / 2, y + 1, TEXT);
    }
}
