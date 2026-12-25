package knightminer.ceramics.items;

import dev.vladeezyy.kilnwork.platform.KilnworkPlatform;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import knightminer.ceramics.Ceramics;
import knightminer.ceramics.Registration;
import knightminer.ceramics.recipe.CeramicsTags;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult.Type;
import dev.vladeezyy.kilnwork.fluid.api.FluidStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Consumer;

/**
 * Clay bucket that holds arbitrary fluids
 */
public class FluidClayBucketItem extends BaseClayBucketItem {
	/** Tag name for fluid in a bucket in 1.20, used to read old worlds */
	public static final String TAG_FLUID = "fluid";

	public FluidClayBucketItem(boolean isCracked, Properties props) {
		super(isCracked, props);
	}


	/* Bucket behavior */

	@Override
	public InteractionResult use(Level world, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		Fluid fluid = this.getFluid(stack);
		if (fluid == Fluids.EMPTY) {
			return InteractionResult.FAIL;
		}
		BlockHitResult trace = getPlayerPOVHitResult(world, player, ClipContext.Fluid.NONE);

		// if we missed, do nothing
		if (trace.getType() != Type.BLOCK) {
			return InteractionResult.PASS;
		}

		// normal fluid logic
		BlockPos pos = trace.getBlockPos();
		Direction direction = trace.getDirection();
		BlockPos offset = pos.relative(direction);

		// ensure we can place a fluid there
		if (world.mayInteract(player, pos) && player.mayUseItemAt(offset, direction, stack)) {
			BlockState state = world.getBlockState(pos);
			BlockPos fluidPos = state.getBlock() instanceof LiquidBlockContainer container && container.canPlaceLiquid(player, world, pos, state, fluid.defaultFluidState()) ? pos : offset;
			if (this.tryPlaceContainedLiquid(player, world, fluidPos, stack, trace)) {
				onLiquidPlaced(player, fluid, world, stack, fluidPos);
				if (player instanceof ServerPlayer server) {
					CriteriaTriggers.PLACED_BLOCK.trigger(server, fluidPos, stack);
				}

				player.awardStat(Stats.ITEM_USED.get(this));
				return InteractionResult.SUCCESS.heldItemTransformedTo(emptyBucket(stack, player));
			}
		}
		return InteractionResult.FAIL;
	}

	/**
	 * Called when a liquid is placed in world
	 * @param player Player placing the liquid
	 * @param fluid  Fluid to place
	 * @param world  World instance
	 * @param stack  Stack instance
	 * @param pos    Position to place the world
	 */
	private static void onLiquidPlaced(Player player, Fluid fluid, Level world, ItemStack stack, BlockPos pos) {
		// TODO: is this bad?
		Item item = BuiltInRegistries.ITEM.getValue(fluid.getBucket());
		if (item instanceof BucketItem bucket) {
			bucket.checkExtraContent(player, world, stack, pos);
		}
	}

	// TODO: possibly migrate to the Forge method
	private boolean tryPlaceContainedLiquid(@Nullable Player player, Level world, BlockPos pos, ItemStack stack, @Nullable BlockHitResult trace) {
		Fluid fluid = this.getFluid(stack);
		if (!(fluid instanceof FlowingFluid flowingFluid)) {
			return false;
		}

		BlockState state = world.getBlockState(pos);
		Block block = state.getBlock();
		boolean replaceable = state.canBeReplaced(fluid);
		if (state.isAir() || replaceable || block instanceof LiquidBlockContainer container && container.canPlaceLiquid(player, world, pos, state, fluid.defaultFluidState())) {
			if (world.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos) && fluid.defaultFluidState().is(FluidTags.WATER)) {
				world.playSound(player, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F + (world.getRandom().nextFloat() - world.getRandom().nextFloat()) * 0.8F);

				for(int l = 0; l < 8; ++l) {
					world.addParticle(ParticleTypes.LARGE_SMOKE, pos.getX() + Math.random(), pos.getY() + Math.random(), pos.getZ() + Math.random(), 0.0D, 0.0D, 0.0D);
				}
				return true;
			} else if (block instanceof LiquidBlockContainer container && container.canPlaceLiquid(player, world, pos, state, fluid.defaultFluidState())) {
				if (container.placeLiquid(world, pos, state, flowingFluid.getSource())) {
					playEmptySound(fluid, player, world, pos);
				}
				return true;
			} else {
				if (!world.isClientSide() && replaceable && !state.liquid()) {
					world.destroyBlock(pos, true);
				}

				if (!world.setBlock(pos, fluid.defaultFluidState().createLegacyBlock(), 11) && !state.getFluidState().isSource()) {
					return false;
				}

				playEmptySound(fluid, player, world, pos);
				return true;
			}
		}
		if (trace == null) {
			return false;
		}
		return this.tryPlaceContainedLiquid(player, world, trace.getBlockPos().relative(trace.getDirection()), stack, null);
	}

	/**
	 * Plays the sound on emptying the bucket
	 * @param fluid   Fluid placed
	 * @param player  Player accessing the bucket
	 * @param world   World instance
	 * @param pos     Position of sound
	 */
	private static void playEmptySound(Fluid fluid, @Nullable Player player, LevelAccessor world, BlockPos pos) {
		SoundEvent sound = KilnworkPlatform.get().fluidEmptySound(new FluidStack(fluid, FluidStack.BUCKET_VOLUME));
		if (sound == null) {
			sound = fluid.defaultFluidState().is(FluidTags.LAVA) ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY;
		}
		world.playSound(player, pos, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
	}


	/* Bucket properties */

	@Override
	public Fluid getFluid(ItemStack stack) {
		Fluid fluid = stack.get(Registration.BUCKET_FLUID.get());
		if (fluid != null) {
			return fluid;
		}
		// bucket from a 1.20 world, not converted yet
		String legacy = getLegacyString(stack, TAG_FLUID);
		if (legacy != null) {
			Identifier location = Identifier.tryParse(legacy);
			if (location != null) {
				return BuiltInRegistries.FLUID.getValue(location);
			}
		}
		return Fluids.EMPTY;
	}

	/**
	 * Sets the fluid for the given stack
	 * @param stack  Item stack instance
	 * @param fluid  Fluid instance
	 * @return  Modified stack
	 */
	protected static ItemStack setFluid(ItemStack stack, Fluid fluid) {
		stack.set(Registration.BUCKET_FLUID.get(), fluid);
		// since 26.3 fuel is a component, a lava bucket burns as the vanilla one
		if (fluid == Fluids.LAVA) {
			stack.set(DataComponents.COOKING_FUEL, new CookingFuel(ContextIntProviders.COOKING_TIME_LAVA_BUCKET, ContextFloatProviders.COOKING_DEFAULT_SPEED_MULTIPLIER));
		} else {
			stack.remove(DataComponents.COOKING_FUEL);
		}
		return stack;
	}

	@Override
	protected void migrateLegacy(ItemStack stack) {
		if (getLegacyString(stack, TAG_FLUID) != null) {
			Fluid fluid = getFluid(stack);
			removeLegacyTag(stack, TAG_FLUID);
			if (fluid != Fluids.EMPTY) {
				setFluid(stack, fluid);
			}
		}
	}


	/* Item stack properties */

	@Override
	public Component getName(ItemStack stack) {
		Fluid fluid = getFluid(stack);
		if(fluid == Fluids.EMPTY) {
			return super.getName(stack);
		}
		// if the specific fluid is translatable, use that
		String key = this.getDescriptionId();
		Identifier location = BuiltInRegistries.FLUID.getKey(fluid);
		String fluidKey = String.format("%s.%s.%s", key, location.getNamespace(), location.getPath());
		MutableComponent component;
		if (Language.getInstance().has(fluidKey)) {
			component = Component.translatable(fluidKey);
		} else {
			component = Component.translatable(key + ".filled", new FluidStack(fluid, FluidStack.BUCKET_VOLUME).getHoverName());
		}
		// display name in red
		return component.withStyle(ChatFormatting.RED);
	}

	@Override
	public void addVariants(Consumer<ItemStack> consumer) {
		// add all fluids that the bucket can be filled with
		for (Fluid fluid : BuiltInRegistries.FLUID) {
			// skip flowing fluids (we have still) and milks
			// include cracked if cracked, non-cracked if not cracked
			if (isVisible(fluid) && isCracked == doesCrack(fluid)) {
				consumer.accept(setFluid(new ItemStack(this), fluid));
			}
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flagIn) {
		if (isCracked) {
			tooltip.accept(Component.translatable(this.getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
		}
	}

  // NeoForge extension method (overrides it there by signature)
	public String getCreatorModId(HolderLookup.Provider registries, ItemStack stack) {
		Fluid fluid = getFluid(stack);
		if (fluid != Fluids.EMPTY) {
			String namespace = BuiltInRegistries.FLUID.getKey(fluid).getNamespace();
			if (!"minecraft".equals(namespace)) {
				return namespace;
			}
		}
		return Ceramics.MOD_ID;
	}


	/* Helpers */

	/**
	 * Checks if the given fluid is visible in creative
	 * @param fluid  Fluid to check
	 * @return  True if its visible
	 */
	private static boolean isVisible(Fluid fluid) {
		// hide empty and milk (milk shows in its own bucket
		if (fluid == Fluids.EMPTY || isMilk(fluid)) {
			return false;
		}
		// must be a source, have a bucket, and not be hidden
		return fluid.defaultFluidState().isSource() && BuiltInRegistries.ITEM.getValue(fluid.getBucket()) != Items.AIR && !fluid.defaultFluidState().is(CeramicsTags.Fluids.HIDE_IN_BUCKET);
	}
}
