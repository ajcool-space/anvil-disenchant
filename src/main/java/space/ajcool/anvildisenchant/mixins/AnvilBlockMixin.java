package space.ajcool.anvildisenchant.mixins;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import space.ajcool.anvildisenchant.AnvilDisenchant;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Mixin(AnvilBlock.class)
abstract class AnvilBlockMixin
{
    @Inject(method="onLand", at=@At("TAIL"))
    private void disenchantItems$onLand(Level level, BlockPos pos, BlockState state, BlockState replacedBlock,
                                        FallingBlockEntity entity, CallbackInfo ci)
    {
        AnvilDisenchant.crush(level, pos, state, entity);
    }
}
