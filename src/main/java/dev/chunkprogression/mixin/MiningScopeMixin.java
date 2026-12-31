package dev.chunkprogression.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.chunkprogression.ChunkProgression;
import dev.chunkprogression.Progression;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Includes server mods which break additional blocks directly during a vanilla break callback. */
@Mixin(value=ServerPlayerInteractionManager.class,priority=2000)
abstract class MiningScopeMixin {
    @Shadow @Final protected ServerPlayerEntity player;
    @WrapMethod(method="tryBreakBlock")
    private boolean progression$mine(BlockPos pos,Operation<Boolean> original){
        Progression engine=ChunkProgression.engine;
        if(engine==null)return original.call(pos);
        if(!engine.open(player.getServerWorld(),pos))return false;
        var previous=engine.miningScope.enter(player);
        try{return original.call(pos);}
        finally{engine.miningScope.restore(previous);}
    }
}
