package com.ylkkx.jeiknowledge.mixin;

import com.ylkkx.jeiknowledge.client.KnowledgeClient;
import com.ylkkx.jeiknowledge.config.JeiConfig;

import mezz.jei.Internal;
import mezz.jei.api.gui.IDrawableStatic;
import mezz.jei.gui.ingredients.GuiIngredient;
import mezz.jei.gui.ingredients.GuiIngredientGroup;
import mezz.jei.gui.recipes.RecipeLayout;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Mixin(value = RecipeLayout.class, remap = false)
public class RecipeSlotLockMixin {

    private static final ResourceLocation LOCK_TEXTURE =
            new ResourceLocation("jeiknowledge", "textures/gui/lock.png");

    private static IDrawableStatic lockIcon;

    @Shadow
    @Final
    private Map guiIngredientGroups;

    @Inject(
            method = "drawRecipe(Lnet/minecraft/client/Minecraft;II)V",
            at = @At("RETURN"),
            remap = false
    )
    private void jeiknowledge$drawKnowledgeLocks(Minecraft mc, int mouseX, int mouseY, CallbackInfo ci) {
        if (!JeiConfig.isGateEnabled()) {
            return;
        }
        if (this.guiIngredientGroups == null || this.guiIngredientGroups.isEmpty()) {
            return;
        }
        IDrawableStatic icon = jeiknowledge$lockIcon();
        if (icon == null) {
            return;
        }

        RecipeLayout self = (RecipeLayout) (Object) this;
        int originX = self.getPosX();
        int originY = self.getPosY();

        List<int[]> positions = new ArrayList<int[]>();
        for (Object rawGroup : this.guiIngredientGroups.values()) {
            if (!(rawGroup instanceof GuiIngredientGroup)) {
                continue;
            }
            GuiIngredientGroup<?> group = (GuiIngredientGroup<?>) rawGroup;
            @SuppressWarnings("rawtypes")
            Map slots = group.getGuiIngredients();
            if (slots == null || slots.isEmpty()) {
                continue;
            }
            for (Object rawSlot : slots.values()) {
                if (!(rawSlot instanceof GuiIngredient)) {
                    continue;
                }
                GuiIngredient<?> slot = (GuiIngredient<?>) rawSlot;
                Object shown = slot.getDisplayedIngredient();
                if (shown == null || !KnowledgeClient.isIngredientLocked(shown)) {
                    continue;
                }
                Rectangle rect = slot.getRect();
                if (rect == null || rect.width <= 0 || rect.height <= 0) {
                    continue;
                }
                positions.add(new int[]{
                        originX + rect.x,
                        originY + rect.y + rect.height - icon.getHeight()
                });
            }
        }
        if (positions.isEmpty()) {
            return;
        }

        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, 200.0F);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        for (int[] pos : positions) {
            icon.draw(mc, pos[0], pos[1]);
        }
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    private static IDrawableStatic jeiknowledge$lockIcon() {
        if (lockIcon == null) {
            try {
                lockIcon = Internal.getHelpers().getGuiHelper()
                        .drawableBuilder(LOCK_TEXTURE, 4, 3, 7, 9)
                        .setTextureSize(16, 16)
                        .build();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return lockIcon;
    }
}
