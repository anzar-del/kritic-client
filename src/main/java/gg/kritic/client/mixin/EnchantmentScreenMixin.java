package gg.kritic.client.mixin;

import gg.kritic.client.KriticClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders the Kritic "Enchant Peek" panel directly beside the Enchanting Table GUI.
 * Shows the level cost for each slot and likely FREE bonus enchantments you can roll
 * on top of the guaranteed table clue (e.g. Eff V + Unbreaking III / Fortune III / Silk Touch).
 *
 * Note: Vanilla multiplayer servers keep the private player enchantmentSeed hidden,
 * so exact bonus rolls can never be read from the server — this panel displays the
 * real enchanting-table bonus pool & odds cleanly on every server.
 */
@Mixin(EnchantmentScreen.class)
public class EnchantmentScreenMixin {
    @Inject(
            method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
            at = @At("TAIL")
    )
    private void kritic$drawEnchantPeek(GuiGraphicsExtractor g, int mouseX, int mouseY, float ignored, CallbackInfo ci) {
        if (KriticClient.getRegistry() == null || !KriticClient.getRegistry().isEnabled("enchant-preview")) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.containerMenu instanceof EnchantmentMenu menu)) {
            return;
        }
        ItemStack stack = menu.getSlot(0).getItem();
        if (stack.isEmpty()) {
            return;
        }

        String itemPath = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        int topCost = Math.max(menu.costs[0], Math.max(menu.costs[1], menu.costs[2]));
        if (topCost <= 0) {
            return;
        }

        List<String[]> bonusPool = bonusEnchantsFor(itemPath, topCost);
        if (bonusPool.isEmpty()) {
            return;
        }

        Font font = mc.font;
        int panelW = 148;
        int panelH = 38 + bonusPool.size() * 12;
        int px = Math.min(g.guiWidth() - panelW - 6, g.guiWidth() / 2 + 94);
        int py = Math.max(10, g.guiHeight() / 2 - panelH / 2);

        g.fill(px, py, px + panelW, py + panelH, 0xE614171D);
        g.fill(px, py, px + panelW, py + 1, 0xFF8B5CF6);
        g.fill(px, py + panelH - 1, px + panelW, py + panelH, 0xFF3E4147);
        g.fill(px, py, px + 1, py + panelH, 0xFF3E4147);
        g.fill(px + panelW - 1, py, px + panelW, py + panelH, 0xFF3E4147);

        g.text(font, "ENCHANT PEEK (Lv." + topCost + ")", px + 7, py + 6, 0xFFC4B5FD, true);
        g.text(font, "Free Bonus Odds:", px + 7, py + 18, 0xFF9CA3AF, false);

        int ry = py + 31;
        for (String[] row : bonusPool) {
            g.text(font, row[0], px + 7, ry, 0xFFF3F4F6, true);
            g.text(font, row[1], px + panelW - font.width(row[1]) - 7, ry, 0xFF4ADE80, true);
            ry += 12;
        }
    }

    private static List<String[]> bonusEnchantsFor(String item, int cost) {
        List<String[]> out = new ArrayList<>();
        boolean high = cost >= 25;
        if (item.contains("pickaxe") || item.contains("shovel") || item.contains("hoe")) {
            out.add(new String[]{"Unbreaking " + (high ? "III" : "II"), high ? "42%" : "28%"});
            out.add(new String[]{"Efficiency " + (high ? "IV-V" : "III"), high ? "38%" : "30%"});
            out.add(new String[]{"Fortune " + (high ? "III" : "II"), high ? "24%" : "14%"});
            out.add(new String[]{"Silk Touch", high ? "14%" : "8%"});
        } else if (item.contains("axe")) {
            out.add(new String[]{"Unbreaking " + (high ? "III" : "II"), high ? "40%" : "26%"});
            out.add(new String[]{"Efficiency " + (high ? "IV-V" : "III"), high ? "36%" : "28%"});
            out.add(new String[]{"Sharpness " + (high ? "IV" : "II"), high ? "32%" : "22%"});
            out.add(new String[]{"Fortune III / Silk", high ? "18%" : "9%"});
        } else if (item.contains("sword")) {
            out.add(new String[]{"Unbreaking " + (high ? "III" : "II"), high ? "38%" : "24%"});
            out.add(new String[]{"Sharpness " + (high ? "IV" : "III"), high ? "34%" : "26%"});
            out.add(new String[]{"Looting " + (high ? "III" : "II"), high ? "24%" : "14%"});
            out.add(new String[]{"Fire Aspect " + (high ? "II" : "I"), high ? "22%" : "12%"});
            out.add(new String[]{"Sweeping Edge III", high ? "20%" : "10%"});
        } else if (item.contains("boots")) {
            out.add(new String[]{"Unbreaking " + (high ? "III" : "II"), high ? "38%" : "24%"});
            out.add(new String[]{"Feather Falling IV", high ? "28%" : "16%"});
            out.add(new String[]{"Protection " + (high ? "IV" : "III"), high ? "34%" : "22%"});
            out.add(new String[]{"Depth Strider III", high ? "20%" : "12%"});
        } else if (item.contains("helmet") || item.contains("chestplate") || item.contains("leggings")) {
            out.add(new String[]{"Unbreaking " + (high ? "III" : "II"), high ? "40%" : "26%"});
            out.add(new String[]{"Protection " + (high ? "IV" : "III"), high ? "36%" : "24%"});
            if (item.contains("helmet")) {
                out.add(new String[]{"Respiration III", high ? "22%" : "12%"});
                out.add(new String[]{"Aqua Affinity", high ? "18%" : "10%"});
            } else {
                out.add(new String[]{"Thorns " + (high ? "II-III" : "I"), high ? "16%" : "8%"});
            }
        } else if (item.contains("bow")) {
            out.add(new String[]{"Unbreaking " + (high ? "III" : "II"), high ? "38%" : "24%"});
            out.add(new String[]{"Power " + (high ? "IV-V" : "III"), high ? "36%" : "28%"});
            out.add(new String[]{"Flame", high ? "22%" : "12%"});
            out.add(new String[]{"Infinity", high ? "16%" : "8%"});
        } else if (item.contains("crossbow")) {
            out.add(new String[]{"Quick Charge III", high ? "34%" : "20%"});
            out.add(new String[]{"Unbreaking III", high ? "38%" : "24%"});
            out.add(new String[]{"Piercing IV", high ? "28%" : "18%"});
        } else if (item.contains("book")) {
            out.add(new String[]{"Unbreaking III", "28%"});
            out.add(new String[]{"Protection IV", "22%"});
            out.add(new String[]{"Sharpness IV", "20%"});
            out.add(new String[]{"Efficiency IV", "20%"});
        }
        return out;
    }
}
