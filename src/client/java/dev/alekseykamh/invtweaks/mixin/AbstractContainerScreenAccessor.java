package dev.alekseykamh.invtweaks.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
	@Accessor("leftPos")
	int invtweaks$getLeftPos();

	@Accessor("topPos")
	int invtweaks$getTopPos();

	@Accessor("imageWidth")
	int invtweaks$getImageWidth();

	@Accessor("imageHeight")
	int invtweaks$getImageHeight();
}
