package dev.chunkprogression.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.*;
import dev.chunkprogression.Relics;
import org.joml.Matrix4f;

final class Veil {
    static long lastHum,glitch;
    static void sound(String sound,float volume){
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvent.of(Relics.id(sound)),1,volume));
    }
    static void tick(MinecraftClient c){
        if(c.player==null||c.world==null||ProgressionClient.view==null)return;
        if(System.currentTimeMillis()-lastHum<35000)return;
        for(Direction d:Direction.Type.HORIZONTAL)if(ProgressionClient.hidden(c.player.getBlockPos().offset(d,3))){
            lastHum=System.currentTimeMillis();sound("veil",.08f);break;
        }
    }
    static void draw(WorldRenderContext ctx){
        if(ProgressionClient.view==null||ctx.matrixStack()==null)return;
        Vec3d eye=ctx.camera().getPos();Matrix4f matrix=ctx.matrixStack().peek().getPositionMatrix();
        BufferBuilder b=null;
        int cx=MathHelper.floor(eye.x)>>4,cz=MathHelper.floor(eye.z)>>4;
        double time=System.nanoTime()/1e9;
        int low=(MathHelper.floor(eye.y)>>2)*4-64;
        int high=low+128;
        for(int x=cx-3;x<=cx+3;x++)for(int z=cz-3;z<=cz+3;z++){
            BlockPos center=new BlockPos(x*16+8,0,z*16+8);
            if(ProgressionClient.hidden(center))continue;
            for(Direction d:Direction.Type.HORIZONTAL){
                if(!ProgressionClient.hidden(center.offset(d,16)))continue;
                if(b==null)b=Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS,VertexFormats.POSITION_COLOR);
                int dx=d.getOffsetX(),dz=d.getOffsetZ();
                float sx=(float)(center.getX()+dx*7.98-eye.x-dz*8),sz=(float)(center.getZ()+dz*7.98-eye.z+dx*8);
                // Each face is one tiled surface. Borders and luminous bands occupy their
                // own strips, so no coplanar overlays can fight with each other.
                for(int y=low;y<high;y+=4){
                    float yy=(float)(y-eye.y),height=Math.min(4,high-y);
                    double wave=(Math.sin(y*.12+time*.45)+1)*.5;
                    int shade=rgba(22+(int)(12*wave),13,48+(int)(15*wave),161);
                    int glow=rgba(140,95,229,170),edge=rgba(94,62,165,161);
                    for(int j=0;j<4;j++){
                        float u=j*4f;
                        tile(b,matrix,sx,sz,dz,-dx,u,u+.055f,yy,yy+height,edge,edge);
                        float split=Math.min(.055f,height);
                        tile(b,matrix,sx,sz,dz,-dx,u+.055f,u+4,yy,yy+split,glow,glow);
                        if(height>split){
                            float mid=u+2,half=yy+height*.50f;
                            int core=rgba(72+(int)(wave*15),42,130,126);
                            tileCorners(b,matrix,sx,sz,dz,-dx,u+.055f,mid,yy+split,half,shade,shade,core,shade);
                            tileCorners(b,matrix,sx,sz,dz,-dx,mid,u+4,yy+split,half,shade,shade,shade,core);
                            tileCorners(b,matrix,sx,sz,dz,-dx,u+.055f,mid,half,yy+height,shade,core,shade,shade);
                            tileCorners(b,matrix,sx,sz,dz,-dx,mid,u+4,half,yy+height,core,shade,shade,shade);
                        }
                    }
                }
            }
        }
        if(b==null)return;
        BuiltBuffer mesh=b.endNullable();if(mesh==null)return;
        RenderSystem.enableDepthTest();RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();RenderSystem.depthMask(false);RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        try{BufferRenderer.drawWithGlobalProgram(mesh);}
        finally{RenderSystem.depthMask(true);RenderSystem.enableCull();RenderSystem.disableBlend();}
    }
    private static int rgba(int r,int g,int b,int a){return (a<<24)|(r<<16)|(g<<8)|b;}
    private static void tile(VertexConsumer v,Matrix4f m,float x,float z,int dx,int dz,float u,float end,float y,float top,int bottomColor,int topColor){
        tileCorners(v,m,x,z,dx,dz,u,end,y,top,bottomColor,bottomColor,topColor,topColor);
    }
    private static void tileCorners(VertexConsumer v,Matrix4f m,float x,float z,int dx,int dz,float u,float end,float y,float top,int a,int b,int c,int d){
        v.vertex(m,x+dx*u,y,z+dz*u).color(a);
        v.vertex(m,x+dx*end,y,z+dz*end).color(b);
        v.vertex(m,x+dx*end,top,z+dz*end).color(c);
        v.vertex(m,x+dx*u,top,z+dz*u).color(d);
    }
}
