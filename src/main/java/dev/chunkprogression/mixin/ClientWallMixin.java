package dev.chunkprogression.mixin;
import dev.chunkprogression.Boundary;
import dev.chunkprogression.client.ProgressionClient;
import net.minecraft.entity.Entity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Entity.class)
abstract class ClientWallMixin {
    @ModifyVariable(method="move",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private Vec3d progression$slide(Vec3d delta){
        if(!((Object)this instanceof ClientPlayerEntity player))return delta;
        Boundary.Motion m=Boundary.bounce(ProgressionClient::accessible,player.getX(),player.getZ(),delta.x,delta.z,.301);
        if(!m.hitX()&&!m.hitZ())return delta;
        if(m.hitX())dev.chunkprogression.client.Veil.contact(player.getX()+m.dx(),player.getY()+1,player.getZ()+m.dz(),true);
        if(m.hitZ())dev.chunkprogression.client.Veil.contact(player.getX()+m.dx(),player.getY()+1,player.getZ()+m.dz(),false);
        Vec3d v=player.getVelocity();
        player.setVelocity(m.hitX()?0:v.x,v.y,m.hitZ()?0:v.z);
        return new Vec3d(m.dx(),delta.y,m.dz());
    }
}
