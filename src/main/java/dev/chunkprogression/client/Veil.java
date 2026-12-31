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
            if(now-lastHum>18000){lastHum=now;sound("veil",.14f);}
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
                    int a=(int)(94+25*Math.sin(y*.3+time));
                    plane(v,m,sx,sz,dz*16,-dx*16,y,y+4,27,16,57,a);
                    float pulse=y+(float)((time*.45)%4);
                    plane(v,m,sx,sz,dz*16,-dx*16,pulse,pulse+.036f,163,135,255,120);
                }
                // Animated filaments and drifting glints close to the viewer.
                for(int j=0;j<32;j++){
                    float u=j*.5f;
                    double phase=(dx==0?center.getX()+dz*u:center.getZ()-dx*u)*.33;
                    float wave=(float)(.24*Math.sin(phase+time)+.10*Math.cos(phase*3-time*.6));
                    float x0=sx+dz*u,z0=sz-dx*u;
                    for(int h=-2;h<=2;h++){
                        float top=y0+4*h+wave+1.85f;
                        plane(v,m,x0,z0,dz*.50f,-dx*.50f,top-.35f,top+.35f,118,49,220,19);
                        plane(v,m,x0,z0,dz*.50f,-dx*.50f,top,top+.025f,160,104,255,78);
                    }
                    float sparkle=(float)((time*.44+j*17.7)%19)-9;
                    plane(v,m,x0,z0,dz*.04f,-dx*.04f,sparkle,sparkle+.055f,177,233,255,180);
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
