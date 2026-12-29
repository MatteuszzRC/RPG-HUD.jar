package dev.rpghud;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GuiPipeline;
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
	private static final int PANEL = 0xA0000000, WHITE = 0xFFFFFFFF, GRAY = 0xFFAAAAAA;
	private static final double TARGET_RANGE = 24;
	private static boolean enabled = true;

	@Override
	public void onInitializeClient() {
		KeyMapping toggle = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.rpghud.toggle", InputConstants.KEY_H, KeyMapping.Category.MISC));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (toggle.consumeClick()) enabled = !enabled;
		});

		// Esconde as barras originais enquanto o HUD RPG está ligado
		for (Identifier id : new Identifier[] { VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR,
				VanillaHudElements.FOOD_BAR, VanillaHudElements.MOB_EFFECTS }) {
			HudElementRegistry.replaceElement(id, original -> graphics -> {
				if (!enabled) original.extractRenderState(graphics);
			});
		}

		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
				Identifier.fromNamespaceAndPath("rpghud", "hud"), RpgHud::draw);
	}

	private static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (!enabled || player == null || mc.level == null || player.isSpectator()) return;

		drawStatus(g, mc, player);
		drawEquipment(g, mc, player);
		drawCompass(g, mc, player);
		drawTarget(g, mc, player);
		drawEffects(g, mc, player);
	}

	private static void drawStatus(GuiGraphicsExtractor g, Minecraft mc, LocalPlayer p) {
		g.fill(2, 2, 36, 36, PANEL);
		portrait(g, p, 3, 3, 35, 35);

		float hp = p.getHealth() + p.getAbsorptionAmount();
		bar(g, mc, 38, 4, 100, hp, p.getMaxHealth(), 0xFFC80000);
		bar(g, mc, 38, 15, 80, p.getFoodData().getFoodLevel(), 20, 0xFF3CB400);
		if (p.getAirSupply() < p.getMaxAirSupply()) {
			bar(g, mc, 38, 26, 70, Math.max(0, p.getAirSupply()) / 20f, p.getMaxAirSupply() / 20f, 0xFF2A7FD4);
		}

		// Horário do mundo: tick 0 = 06:00
		long ticks = mc.level.getDefaultClockTime() % 24000;
		long hour = (ticks / 1000 + 6) % 24;
		long minute = ticks % 1000 * 60 / 1000;
		g.text(mc.font, String.format("%02d:%02d", hour, minute), 4, 39, 0xFFFFAA00);
		g.text(mc.font, "Nv " + p.experienceLevel, 40, 39, 0xFF80FF20);
	}

	private static void drawEquipment(GuiGraphicsExtractor g, Minecraft mc, LocalPlayer p) {
		int y = 50;
		for (EquipmentSlot slot : new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST,
				EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND }) {
			ItemStack stack = p.getItemBySlot(slot);
			if (stack.isEmpty() || !stack.isDamageableItem()) continue;
			int max = stack.getMaxDamage();
			int left = max - stack.getDamageValue();
			int color = left * 4 < max ? 0xFFFF5555 : left * 2 < max ? 0xFFFFFF55 : WHITE;
			row(g, mc, stack, left + "/" + max, y, color);
			y += 18;
		}

		int torches = 0;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			ItemStack stack = p.getInventory().getItem(i);
			if (stack.is(Items.TORCH)) torches += stack.getCount();
		}
		if (torches > 0) row(g, mc, new ItemStack(Items.TORCH), "x " + torches, y, WHITE);

		// Selo de armadura acima da hotbar
		if (p.getArmorValue() > 0) {
			int x = g.guiWidth() / 2 - 91;
			int by = g.guiHeight() - 52;
			g.fill(x, by, x + 34, by + 18, PANEL);
			g.item(new ItemStack(Items.IRON_CHESTPLATE), x + 1, by + 1);
			g.text(mc.font, String.valueOf(p.getArmorValue()), x + 19, by + 5, WHITE);
		}
	}

	private static void row(GuiGraphicsExtractor g, Minecraft mc, ItemStack stack, String text, int y, int color) {
		g.fill(2, y, 68, y + 17, PANEL);
		g.item(stack, 3, y);
		g.text(mc.font, text, 22, y + 5, color);
	}

	private static void drawCompass(GuiGraphicsExtractor g, Minecraft mc, LocalPlayer p) {
		int cx = g.guiWidth() / 2;
		g.fill(cx - 75, 1, cx + 75, 23, PANEL);
		String[] names = { "S", "O", "N", "L" }; // yaw 0, 90, 180, 270
		for (int i = 0; i < 4; i++) {
			float diff = ((i * 90 - p.getYRot()) % 360 + 540) % 360 - 180;
			if (Math.abs(diff) <= 75) g.centeredText(mc.font, names[i], cx + Math.round(diff * 0.9f), 3, WHITE);
		}
		g.centeredText(mc.font, String.valueOf(p.getBlockX()), cx - 48, 13, GRAY);
		g.centeredText(mc.font, String.valueOf(p.getBlockY()), cx, 13, GRAY);
		g.centeredText(mc.font, String.valueOf(p.getBlockZ()), cx + 48, 13, GRAY);
	}

	private static void drawTarget(GuiGraphicsExtractor g, Minecraft mc, LocalPlayer p) {
		LivingEntity target = findTarget(mc, p);
		if (target == null) return;
		int x = g.guiWidth() / 2 - 80;
		g.fill(x, 26, x + 34, 60, PANEL);
		portrait(g, target, x + 1, 27, x + 33, 59);
		g.text(mc.font, target.getDisplayName(), x + 40, 30, WHITE);
		bar(g, mc, x + 36, 42, 110, target.getHealth(), target.getMaxHealth(), 0xFFC80000);
	}

	private static LivingEntity findTarget(Minecraft mc, LocalPlayer p) {
		Vec3 eye = p.getEyePosition();
		Vec3 end = eye.add(p.getViewVector(1).scale(TARGET_RANGE));
		LivingEntity best = null;
		double bestDistance = Double.MAX_VALUE;
		for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class,
				p.getBoundingBox().inflate(TARGET_RANGE), e -> e != p && e.isAlive() && !e.isInvisible())) {
			var hit = e.getBoundingBox().inflate(0.2).clip(eye, end);
			if (hit.isEmpty() || !p.hasLineOfSight(e)) continue;
			double distance = eye.distanceToSqr(hit.get());
			if (distance < bestDistance) {
				best = e;
				bestDistance = distance;
			}
		}
		return best;
	}

	private static void drawEffects(GuiGraphicsExtractor g, Minecraft mc, LocalPlayer p) {
		int x = g.guiWidth() - 30;
		for (MobEffectInstance effect : p.getActiveEffects()) {
			g.fill(x, 2, x + 28, 34, PANEL);
			g.blitSprite(GuiPipeline.TEXTURED, Hud.getMobEffectSprite(effect.getEffect()), x + 5, 4, 18, 18);
			int seconds = effect.getDuration() / 20;
			String time = effect.isInfiniteDuration() ? "∞" : String.format("%d:%02d", seconds / 60, seconds % 60);
			g.centeredText(mc.font, time, x + 14, 24, WHITE);
			x -= 30;
		}
	}

	private static void portrait(GuiGraphicsExtractor g, LivingEntity e, int x0, int y0, int x1, int y1) {
		float biggest = Math.max(e.getBbHeight(), e.getBbWidth() * 1.4f);
		int size = Math.max(1, Math.round((y1 - y0) * 0.8f / biggest));
		EntityPortraitWidget.extractEntityInInventoryFollowsMouse(g, x0, y0, x1, y1, size, 0.0625f, e);
	}

	private static void bar(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int width,
			float value, float max, int color) {
		int filled = Math.round(width * Math.clamp(value / max, 0f, 1f));
		g.fill(x, y, x + width, y + 9, PANEL);
		g.fill(x, y, x + filled, y + 9, color);
		g.text(mc.font, (int) Math.ceil(value) + "/" + (int) Math.ceil(max), x + 3, y + 1, WHITE);
	}
}
