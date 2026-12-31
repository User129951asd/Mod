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
        double time=ClientStyle.wallMotion()?(System.nanoTime()%120000000000L)/1e9:0;
        ClientStyle.Wall style=ClientStyle.wall();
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
                    for(int j=0;j<4;j++){
                        float u=j*4f;
                        // All style effects are vertex colours on this one surface;
                        // there is never a second transparent plane at the same depth.
                        double phase=(center.getX()*dz-center.getZ()*dx+u)*.12+y*.13;
                        double wave=.5+.5*Math.sin(phase+time*Math.PI/12);
                        double waveTop=.5+.5*Math.sin(phase+.52+time*Math.PI/12);
                        double ripple=.5+.5*Math.sin(phase*.57-time*Math.PI/20);
                        double brightness=style.style()==2?.20+.65*wave:.12+.30*wave;
                        int shade=ClientStyle.mix(style.dark(),style.core(),brightness);
                        int topShade=ClientStyle.mix(style.dark(),style.core(),style.style()==2?.20+.65*waveTop:.12+.30*waveTop);
                        int glow=ClientStyle.mix(style.edge(),style.glow(),.35+.5*ripple);
                        int edge=ClientStyle.mix(style.edge(),style.glow(),.10+.20*wave);
                        float border=style.style()==1?.085f:style.style()==2?.022f:style.style()==3?.04f:.055f;
                        float split=Math.min(border,height);
                        tile(b,matrix,sx,sz,dz,-dx,u,u+border,yy,yy+height,edge,edge);
                        tile(b,matrix,sx,sz,dz,-dx,u+border,u+4,yy,yy+split,glow,glow);
                        if(height>split){
                            if(style.style()==3){
                                tile(b,matrix,sx,sz,dz,-dx,u+border,u+4,yy+split,yy+height,shade,topShade);
                            }else{
                                float mid=u+2,half=yy+height*.50f;
                                int core=ClientStyle.mix(shade,style.glow(),style.style()==2?.25+.45*wave:.12+.22*wave);
                                tileCorners(b,matrix,sx,sz,dz,-dx,u+border,mid,yy+split,half,shade,shade,core,shade);
                                tileCorners(b,matrix,sx,sz,dz,-dx,mid,u+4,yy+split,half,shade,shade,shade,core);
                                tileCorners(b,matrix,sx,sz,dz,-dx,u+border,mid,half,yy+height,shade,core,topShade,topShade);
                                tileCorners(b,matrix,sx,sz,dz,-dx,mid,u+4,half,yy+height,core,shade,topShade,topShade);
                            }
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
