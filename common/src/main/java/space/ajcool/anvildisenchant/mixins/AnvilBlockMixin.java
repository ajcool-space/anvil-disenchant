package space.ajcool.anvildisenchant.mixins;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import space.ajcool.anvildisenchant.AnvilDisenchant;

@Mixin(AnvilBlock.class)
abstract class AnvilBlockMixin
{
    @Inject(method = "onLand", at = @At("TAIL"))
    private void disenchantItems$onLand(Level level, BlockPos pos, BlockState state, BlockState replacedBlock,
                                        FallingBlockEntity entity, CallbackInfo ci)
    {
        AnvilDisenchant.crush(level, pos, state, entity);
    }
}
