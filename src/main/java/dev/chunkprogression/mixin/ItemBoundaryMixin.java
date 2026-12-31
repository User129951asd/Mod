package dev.chunkprogression.mixin;

import dev.chunkprogression.Boundary;
import dev.chunkprogression.ChunkProgression;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A dropped item hits the same territorial wall as a player instead of vanishing into a hidden chunk. */
@Mixin(Entity.class)
public abstract class ItemBoundaryMixin {
    @ModifyVariable(method="move",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private Vec3d progression$bounceDroppedItem(Vec3d movement){
        Entity entity=(Entity)(Object)this;
        if(!(entity.getWorld() instanceof ServerWorld world)||ChunkProgression.engine==null)return movement;
        if(entity instanceof net.minecraft.server.network.ServerPlayerEntity){
            Boundary.Motion wall=ChunkProgression.engine.clipPlayer(world,entity.getX(),entity.getZ(),movement.x,movement.z);
            if(wall.hitX()||wall.hitZ()){
                Vec3d v=entity.getVelocity();entity.setVelocity(wall.hitX()?0:v.x,v.y,wall.hitZ()?0:v.z);
                return new Vec3d(wall.dx(),movement.y,wall.dz());
            }
            return movement;
        }
        if(!(entity instanceof ItemEntity))return movement;
        Boundary.Motion m=ChunkProgression.engine.bounceItem(world,entity.getX(),entity.getZ(),movement.x,movement.z);
        if(!m.hitX()&&!m.hitZ())return movement;
        ChunkProgression.engine.itemImpact(entity,m.hitX(),m.hitZ());
        Vec3d v=entity.getVelocity();
        entity.setVelocity(m.hitX()?-v.x*.75:v.x,Math.max(v.y,.08),m.hitZ()?-v.z*.75:v.z);
        return new Vec3d(m.dx(),movement.y,m.dz());
    }
}
