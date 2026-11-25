package dev.alekseykamh.invtweaks.mixin;

import dev.alekseykamh.invtweaks.feature.RandomBlocks;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	/**
	 * Runs before vanilla sends the selected hotbar slot to the server,
	 * so switching the slot here is seen by the server before the block is placed.
	 */
	@Inject(method = "useItemOn", at = @At("HEAD"))
	private void invtweaks$randomizeBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
			CallbackInfoReturnable<InteractionResult> cir) {
		RandomBlocks.beforePlace(player, hand);
	}
}
