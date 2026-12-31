package dev.chunkprogression.client;

import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.*;
import net.minecraft.particle.ParticleTypes;
import dev.chunkprogression.Relics;
import org.joml.Matrix4f;

final class Veil {
    static long lastHum,glitch;
    static void sound(String sound,float volume){
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvent.of(Relics.id(sound)),1,volume));
    }
    static void tick(MinecraftClient c){
        if(c.player==null||c.world==null||ProgressionClient.view==null)return;
        var p=c.player;var pos=p.getBlockPos();
        for(Direction dir:Direction.Type.HORIZONTAL){
            BlockPos wall=pos.offset(dir,4);
            if(!ProgressionClient.hidden(wall))continue;
            long now=System.currentTimeMillis();
            if(now-lastHum>4900){lastHum=now;sound("veil",.26f);}
            int distance=1;
            while(distance<4&&!ProgressionClient.hidden(pos.offset(dir,distance)))distance++;
            var r=c.world.random;
            double x=p.getX(),z=p.getZ(),jitter=r.nextDouble()*5-2.5;
            if(dir.getOffsetX()!=0){x=pos.getX()+.5+dir.getOffsetX()*(distance-.65);z+=jitter;}
            else{z=pos.getZ()+.5+dir.getOffsetZ()*(distance-.65);x+=jitter;}
            c.world.addParticle(ParticleTypes.REVERSE_PORTAL,x,p.getY()+r.nextDouble()*3,z,0,.035,0);
        }
    }
    static void draw(WorldRenderContext ctx){
        if(ProgressionClient.view==null||ctx.consumers()==null||ctx.matrixStack()==null)return;
        Vec3d eye=ctx.camera().getPos();
        Matrix4f m=ctx.matrixStack().peek().getPositionMatrix();
        VertexConsumer v=ctx.consumers().getBuffer(RenderLayer.getDebugQuads());
        int cx=MathHelper.floor(eye.x)>>4,cz=MathHelper.floor(eye.z)>>4;
        double time=System.currentTimeMillis()%100000/1000.;
        for(int x=cx-3;x<=cx+3;x++)for(int z=cz-3;z<=cz+3;z++){
            BlockPos center=new BlockPos(x*16+8,0,z*16+8);
            if(ProgressionClient.hidden(center))continue;
            for(Direction d:Direction.Type.HORIZONTAL){
                if(!ProgressionClient.hidden(center.offset(d,16)))continue;
                int dx=d.getOffsetX(),dz=d.getOffsetZ();
                float sx=(float)(center.getX()+dx*7.97-eye.x-dz*8),sz=(float)(center.getZ()+dz*7.97-eye.z+dx*8);
                float y0=(float)(Math.floor(eye.y/4)*4-eye.y);
                for(int i=-12;i<=12;i++){
                    float y=y0+4*i;
                    int a=(int)(130+30*Math.sin(y*.3+time));
                    plane(v,m,sx,sz,dz*16,-dx*16,y,y+4,30,15,67,a);
                    float pulse=y+(float)((time*.45)%4);
                    plane(v,m,sx,sz,dz*16,-dx*16,pulse,pulse+.036f,163,135,255,120);
                }
                for(int i=0;i<16;i+=4)plane(v,m,sx+dz*i,sz-dx*i,dz*.022f,-dx*.022f,-44,44,133,95,245,80);
            }
        }
    }
    static void plane(VertexConsumer v,Matrix4f m,float x,float z,float dx,float dz,float y,float top,int r,int g,int b,int a){
        v.vertex(m,x,y,z).color(r,g,b,a);v.vertex(m,x+dx,y,z+dz).color(r,g,b,a);
        v.vertex(m,x+dx,top,z+dz).color(r,g,b,a);v.vertex(m,x,top,z).color(r,g,b,a);
    }
}
