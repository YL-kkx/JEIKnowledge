package com.ylkkx.jeiknowledge.mixin;

import com.ylkkx.jeiknowledge.client.KnowledgeClient;

import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.gui.recipes.RecipeLayout;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RecipeLayout.class, remap = false)
public class RecipeLayoutMixin {

    @Shadow
    private IRecipeWrapper recipeWrapper;

    @Shadow
    private IRecipeCategory recipeCategory;

    @Shadow
    private int posX;

    @Shadow
    private int posY;

    @Inject(
            method = "drawOverlays(Lnet/minecraft/client/Minecraft;II)V",
            at = @At("RETURN"),
            remap = false
    )
    private void jeiknowledge$drawLockedOverlay(Minecraft mc, int mouseX, int mouseY, CallbackInfo ci) {
        if (mc == null || recipeWrapper == null || !KnowledgeClient.isReady()
                || KnowledgeClient.isRecipeUnlocked(recipeWrapper)) {
            return;
        }
        int width = 96;
        int height = 64;
        if (recipeCategory != null) {
            IDrawable background = recipeCategory.getBackground();
            if (background != null) {
                width = background.getWidth();
                height = background.getHeight();
            }
        }
        int left = posX;
        int top = posY;

        Gui.drawRect(left, top, left + width, top + height, 0xA0000000);

        Gui.drawRect(left - 1, top - 1, left + width + 1, top, 0xFFFF5555);
        Gui.drawRect(left - 1, top + height, left + width + 1, top + height + 1, 0xFFFF5555);
        Gui.drawRect(left - 1, top, left, top + height, 0xFFFF5555);
        Gui.drawRect(left + width, top, left + width + 1, top + height, 0xFFFF5555);

        String text = I18n.format("jeiknowledge.recipe.locked");
        int textWidth = mc.fontRenderer.getStringWidth(text);
        int textX = left + (width - textWidth) / 2;
        int textY = top + height / 2 - 4;
        mc.fontRenderer.drawStringWithShadow(text, textX, textY, 0xFFFF5555);
    }
}
