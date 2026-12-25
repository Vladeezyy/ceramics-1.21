package knightminer.ceramics.util;

import dev.vladeezyy.kilnwork.fluid.api.FluidStack;
import dev.vladeezyy.kilnwork.platform.KilnworkPlatform;
import net.minecraft.tags.FluidTags;
import knightminer.ceramics.items.FluidClayBucketItem;
import knightminer.ceramics.recipe.CeramicsTags;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import dev.vladeezyy.kilnwork.tag.KilnworkTags;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Common logic to interaction with cauldrons
 */
public class EmptyFluidBucketCauldronInteraction extends EmptyClayBucketCauldronInteraction<Fluid> {
	private final FluidClayBucketItem bucket;
	public EmptyFluidBucketCauldronInteraction(FluidClayBucketItem bucket) {
		this.bucket = bucket;
	}

	@Override
	protected Fluid getContents(ItemStack stack) {
		return bucket.getFluid(stack);
	}

	/**
	 * Converts a fluid to a cauldron
	 * TODO: currently hardcoded to vanilla cauldrons, need a way to generalize this
	 * @param fluid  Fluid input
	 * @return  Cauldron, or null if none exists
	 */
	@Override
	@Nullable
	protected BlockState getFullCauldron(Fluid fluid) {
		if (fluid.defaultFluidState().is(FluidTags.WATER)) {
			return Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3);
		}
		if (fluid.defaultFluidState().is(FluidTags.LAVA)) {
			return Blocks.LAVA_CAULDRON.defaultBlockState();
		}
		if (fluid.defaultFluidState().is(CeramicsTags.Fluids.POWDERED_SNOW)) {
			return Blocks.POWDER_SNOW_CAULDRON.defaultBlockState();
		}
		return null;
	}

	@Override
	protected SoundEvent getSound(Level level, Fluid contents) {
		return Objects.requireNonNullElse(KilnworkPlatform.get().fluidEmptySound(new FluidStack(contents, FluidStack.BUCKET_VOLUME)), SoundEvents.BUCKET_EMPTY);
	}
}
