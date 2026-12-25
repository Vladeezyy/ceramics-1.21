package knightminer.ceramics.items;

import knightminer.ceramics.platform.CeramicsPlatform;
import dev.vladeezyy.kilnwork.platform.KilnworkPlatform;
import dev.vladeezyy.kilnwork.fluid.api.FluidStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import javax.annotation.Nullable;
import knightminer.ceramics.Registration;
import knightminer.ceramics.recipe.CeramicsTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/**
 * Shared logic between the milk and fluid filled clay buckets
 */
@SuppressWarnings("WeakerAccess")
public abstract class BaseClayBucketItem extends Item {
  /** Constant used in rendering items breaking */
  private static final float DEGREE_TO_RAD = (float) Math.PI / 180f;

  /** Fluids that are milk, {@code c:milk} on both loaders */
  private static final net.minecraft.tags.TagKey<Fluid> MILK = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.FLUID, net.minecraft.resources.Identifier.fromNamespaceAndPath("c", "milk"));

  protected boolean isCracked;
  protected BaseClayBucketItem(boolean isCracked, Properties props) {
    super(props);
    this.isCracked = isCracked;
    if (isCracked) {
      CeramicsPlatform.get().onItemDestroyed(this, BaseClayBucketItem::renderBrokenItem);
    }
  }

  /** Crafting remainder of the stack, since 26.1 the item keeps a template of it (vanilla terms of NeoForge's ItemStack#getCraftingRemainder) */
  public static ItemStack remainder(ItemStack stack) {
    ItemStackTemplate template = stack.getItem().getCraftingRemainder();
    return template == null ? ItemStack.EMPTY : template.create();
  }

  /** Returns true if the given bucket is cracked */
  public boolean isCracked() {
    return isCracked;
  }

  /**
   * Gets the fluid from the given clay bucket container
   * @param stack  Bucket stack
   * @return  Fluid contained in the container
   */
  public Fluid getFluid(ItemStack stack) {
    return Fluids.EMPTY;
  }

  @Override
  public Component getName(ItemStack stack) {
    return super.getName(stack).plainCopy().withStyle(ChatFormatting.RED);
  }


  /* Item methods */

  /**
   * Called when an item is destroyed, as in the stack changes from filled to empty
   * @param event  Event context
   */
  /** Adds variants of this item to creative tabs */
  public void addVariants(Consumer<ItemStack> consumer) {
    if (!isCracked) {
      consumer.accept(new ItemStack(this));
    }
  }

  /**
   * Renders a broken item and plays its sound
   * @param player  Player for which the item breaks
   * @param stack  Item breaking
   */
  protected static void renderBrokenItem(Player player, ItemStack stack) {
    // play sound
    Level world = player.level();
    world.playLocalSound(player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_BREAK.value(), player.getSoundSource(), 0.8F, 0.8F + world.getRandom().nextFloat() * 0.4F, false);
    // add particles
    RandomSource rand = player.getRandom();
    ItemParticleOption particle = new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(stack));
    for(int i = 0; i < 5; ++i) {
      Vec3 offset = new Vec3((rand.nextFloat() - 0.5D) * 0.1D, Math.random() * 0.1D + 0.1D, 0.0D);
      offset = offset.xRot(-player.getXRot() * DEGREE_TO_RAD);
      offset = offset.yRot(-player.getYRot() * DEGREE_TO_RAD);
      Vec3 pos = new Vec3((rand.nextFloat() - 0.5D) * 0.3D, -rand.nextFloat() * 0.6D - 0.3D, 0.6D);
      pos = pos.xRot(-player.getXRot() * DEGREE_TO_RAD);
      pos = pos.yRot(-player.getYRot() * DEGREE_TO_RAD);
      pos = pos.add(player.getX(), player.getY() + player.getEyeHeight(), player.getZ());
      // spawnParticle is no-oped on server, need to use server specific variant
      if (world instanceof ServerLevel) {
        ((ServerLevel)world).sendParticles(particle, pos.x, pos.y, pos.z, 1, offset.x, offset.y + 0.05D, offset.z, 0.0D);
      } else {
        world.addParticle(particle, pos.x, pos.y, pos.z, offset.x, offset.y + 0.05D, offset.z);
      }
    }
  }


  /* Bucket handling */

  /**
   * Gets the empty bucket, based on the player's abilities
   * @param stack   Filled bucket
   * @param player  Player placer
   * @return  Empty bucket, may be the original stack
   */
  protected static ItemStack emptyBucket(ItemStack stack, Player player) {
    return !player.isCreative() ? remainder(stack) : stack;
  }

  /**
   * Fills a bucket stack with the given fluid
   * @param originalStack  List of empty buckets
   * @param player        Player instance
   * @param newBucket         Filled bucket stack
   * @return  Stack of buckets
   */
  protected static ItemStack updateBucket(ItemStack originalStack, Player player, ItemStack newBucket) {
    // shrink the stack
    if (player.isCreative()) {
      return originalStack;
    }
    originalStack.shrink(1);
    // fill with fluid
    if (originalStack.isEmpty()) {
      return newBucket;
    }
    addItem(player, newBucket);
    return originalStack;
  }

  /**
   * Adds an item to the player inventory, dropping if there is no space
   * @param player  Player instance
   * @param stack   Stack to add
   */
  protected static void addItem(Player player, ItemStack stack) {
    if (!player.getInventory().add(stack)) {
      player.drop(stack, false, Prediction.SERVER_ONLY);
    }
  }


  /* Fluid handling */

  /**
   * Returns true if the fluid cracks the bucket
   * @param fluid  Fluid to test
   * @return true if it cracks the bucket
   */
  public static boolean doesCrack(Fluid fluid) {
    if (fluid == Fluids.EMPTY) {
      return false;
    }
    // if tags are loaded, we can get the most accurate results
    boolean hotTemperature = KilnworkPlatform.get().fluidTemperature(new FluidStack(fluid, FluidStack.BUCKET_VOLUME)) >= 450;
    if (CeramicsTags.tagsLoaded()) {
      // if the temperature is hot, ensure its not tagged cool
      if (hotTemperature) {
        return !fluid.defaultFluidState().is(CeramicsTags.Fluids.COOL_FLUIDS);
      }
      // if the temperature is cool but tagged hot, it cracks
      return fluid.defaultFluidState().is(CeramicsTags.Fluids.HOT_FLUIDS);
    }

    // no tags, stuck with only temperature
    return hotTemperature;
  }

  /**
   * Returns the stack with the specified fluid
   * @param fluid  Fluid for the bucket
   * @return  Clay bucket containing the given fluid
   */
  public static ItemStack withFluid(Fluid fluid, boolean isCracked) {
    if (!isCracked) {
      isCracked = doesCrack(fluid);
    }
    // special case milk: returns the metadata version
    if (isMilk(fluid)) {
      return withMilk(isCracked);
    }
    // TODO: can this be softcoded?
    if (fluid.defaultFluidState().is(CeramicsTags.Fluids.POWDERED_SNOW)) {
      return withBlock(Blocks.POWDER_SNOW, isCracked);
    }
    // return
    ItemLike item = isCracked ? Registration.CRACKED_FLUID_CLAY_BUCKET : Registration.FLUID_CLAY_BUCKET;
    return FluidClayBucketItem.setFluid(new ItemStack(item.asItem()), fluid);
  }

  /**
   * Returns the stack with the specified block
   * @param block  Block for the bucket
   * @return  Clay bucket containing the given fluid
   */
  public static ItemStack withBlock(Block block, boolean isCracked) {
    return SolidClayBucketItem.setBlock(new ItemStack(
        isCracked || block.defaultBlockState().is(CeramicsTags.Blocks.BUCKET_CRACKING_BLOCKS)
        ? Registration.CRACKED_SOLID_CLAY_BUCKET.get()
        : Registration.SOLID_CLAY_BUCKET.get()
    ), block);
  }

  /**
   * Checks if the given fluid is milk. May give inaccurate results before tags are loaded.
   * @param fluid  Fluid to check
   * @return  True if the fluid is milk
   */
  protected static boolean isMilk(Fluid fluid) {
    return fluid.defaultFluidState().is(MILK);
  }

  /**
   * Gets the bucket with milk based on the given cracked status
   * @return  Stack with milk
   */
  protected static ItemStack withMilk(boolean isCracked) {
    return new ItemStack(isCracked ? Registration.CRACKED_MILK_CLAY_BUCKET.get() : Registration.MILK_CLAY_BUCKET.get());
  }

  /* Worlds from 1.20 */

  /**
   * Reads a string saved by Ceramics for 1.20. The 1.21 world upgrade keeps unknown item NBT as custom data.
   * @param stack  Stack to read
   * @param key    Old NBT key
   * @return  Saved string, or null if missing
   */
  @Nullable
  protected static String getLegacyString(ItemStack stack, String key) {
    CustomData data = stack.get(DataComponents.CUSTOM_DATA);
    if (data != null) {
      return data.copyTag().getString(key).orElse(null);
    }
    return null;
  }

  /**
   * Removes an old NBT key from the custom data of the stack
   * @param stack  Stack to update
   * @param key    Old NBT key
   */
  protected static void removeLegacyTag(ItemStack stack, String key) {
    CustomData data = stack.get(DataComponents.CUSTOM_DATA);
    if (data != null && data.copyTag().contains(key)) {
      CompoundTag tag = data.copyTag();
      tag.remove(key);
      if (tag.isEmpty()) {
        stack.remove(DataComponents.CUSTOM_DATA);
      } else {
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
      }
    }
  }

  /** Converts data saved by Ceramics for 1.20 into components, so old buckets stack and render correctly */
  protected void migrateLegacy(ItemStack stack) {}

  @Override
  public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot) {
    migrateLegacy(stack);
  }
}
