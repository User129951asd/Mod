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

public final class Veil {
    static long lastHum,glitch;
    private record Crack(double x,double y,double z,boolean xAxis,int normal,long start,int variant){}
    private static final java.util.List<Crack> cracks=new java.util.ArrayList<>();
    private static long lastImpact;
    private static int variant;
    public static void reset(){cracks.clear();lastImpact=0;}
    public static void contact(double x,double y,double z,boolean xAxis){
        if(!ClientStyle.wallMotion()||ProgressionClient.view==null)return;
        if(xAxis)x=Math.rint(x/16)*16;else z=Math.rint(z/16)*16;
        int cx=(int)Math.floor(x/16),cz=(int)Math.floor(z/16);
        boolean minus=ProgressionClient.accessible(xAxis?cx-1:cx,xAxis?cz:cz-1),plus=ProgressionClient.accessible(cx,cz);
        if(minus==plus)return;
        long now=System.nanoTime();
        for(Crack cr:cracks)if(cr.xAxis==xAxis&&Math.abs(cr.x-x)<.8&&Math.abs(cr.z-z)<.8&&Math.abs(cr.y-y)<.8&&now-cr.start<1_000_000_000L)return;
        if(cracks.size()>=16)cracks.removeFirst();
        cracks.add(new Crack(x,y,z,xAxis,minus?-1:1,now,variant++%10));
        if(now-lastImpact>450_000_000L){
            lastImpact=now;
            MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(net.minecraft.sound.SoundEvents.BLOCK_BEACON_DEACTIVATE,1.52f+(variant%4)*.06f,.12f));
        }
    }
    public static void punch(){
        MinecraftClient c=MinecraftClient.getInstance();
        if(c.player==null||c.world==null||!ClientStyle.wallMotion())return;
        Vec3d eye=c.player.getEyePos(),dir=c.player.getRotationVec(1);
        double limit=c.player.isCreative()?5.5:4.5;
        if(c.crosshairTarget!=null&&c.crosshairTarget.getType()!=net.minecraft.util.hit.HitResult.Type.MISS)
            limit=Math.min(limit,eye.distanceTo(c.crosshairTarget.getPos())+.02);
        BlockPos prev=BlockPos.ofFloored(eye);
        for(double d=.025;d<=limit;d+=.05){
            Vec3d point=eye.add(dir.multiply(d));BlockPos pos=BlockPos.ofFloored(point);
            if(ProgressionClient.hidden(pos)){
                boolean xAxis=(pos.getX()>>4)!=(prev.getX()>>4);
                contact(point.x,point.y,point.z,xAxis);break;
            }
            prev=pos;
        }
    }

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
        long now=System.nanoTime();
        double time=ClientStyle.wallMotion()?(now%60000000000L)/1e9:0;
        cracks.removeIf(cr->now-cr.start>=1_000_000_000L);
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
                        double wave=.5+.5*Math.sin(phase-time*Math.PI*2/3);
                        double waveTop=.5+.5*Math.sin(phase+.52-time*Math.PI*2/3);
                        double ripple=.5+.5*Math.sin(phase*.57-time*Math.PI*2/5);
                        double brightness=.08+.82*wave*wave;
                        int shade=ClientStyle.mix(style.dark(),style.core(),brightness);
                        int topShade=ClientStyle.mix(style.dark(),style.core(), .08+.82*waveTop*waveTop);
                        int glow=ClientStyle.mix(style.edge(),style.glow(),.10+.88*ripple*ripple);
                        int edge=ClientStyle.mix(style.edge(),style.glow(),.08+.75*wave*wave);
                        float border=style.style()==1?.085f:style.style()==2?.022f:style.style()==3?.04f:.055f;
                        float split=Math.min(border,height);
                        tile(b,matrix,sx,sz,dz,-dx,u,u+border,yy,yy+height,edge,edge);
                        tile(b,matrix,sx,sz,dz,-dx,u+border,u+4,yy,yy+split,glow,glow);
                        if(height>split){
                            if(style.style()==3){
                                tile(b,matrix,sx,sz,dz,-dx,u+border,u+4,yy+split,yy+height,shade,topShade);
                            }else{
                                float mid=u+2,half=yy+height*.50f;
                                int core=ClientStyle.mix(shade,style.glow(), .10+.72*wave*wave);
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
        if(ClientStyle.wallMotion()&&!cracks.isEmpty()){
            if(b==null)b=Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS,VertexFormats.POSITION_COLOR);
            for(Crack cr:cracks)drawCrack(b,matrix,eye,cr,now,style);
        }
        if(b==null)return;
        BuiltBuffer mesh=b.endNullable();if(mesh==null)return;
        RenderSystem.enableDepthTest();RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();RenderSystem.depthMask(false);RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        try{BufferRenderer.drawWithGlobalProgram(mesh);}
        finally{RenderSystem.depthMask(true);RenderSystem.enableCull();RenderSystem.disableBlend();}
    }
    private static void drawCrack(VertexConsumer b,Matrix4f m,Vec3d eye,Crack cr,long now,ClientStyle.Wall style){
        double t=(now-cr.start)/1e9,fade=Math.pow(Math.max(0,1-t),1.25),size=.24+Math.min(1,t*5)*.92;
        int bright=((int)(fade*240)<<24)|(style.glow()&0xffffff);
        int dim=((int)(fade*125)<<24)|(style.glow()&0xffffff);
        // A separate plane a few centimetres inside the wall, not coplanar with it.
        float x=(float)(cr.x-eye.x+(cr.xAxis?cr.normal*.055:0));
        float y=(float)(cr.y-eye.y),z=(float)(cr.z-eye.z+(!cr.xAxis?cr.normal*.055:0));
        java.util.Random random=new java.util.Random(8153L+cr.variant*137L);
        int rays=5+random.nextInt(5);double phase=random.nextDouble()*Math.PI*2;
        for(int i=0;i<rays;i++){
            double angle=phase+i*2*Math.PI/rays+(random.nextDouble()-.5)*.65;
            double length=size*(.55+random.nextDouble()*.7),px=0,py=0;
            int segments=3+random.nextInt(3);
            for(int j=1;j<=segments;j++){
                double f=j/(double)segments,offset=(random.nextDouble()-.5)*.24*size;
                double nx=Math.cos(angle)*length*f-Math.sin(angle)*offset;
                double ny=Math.sin(angle)*length*f+Math.cos(angle)*offset;
                line(b,m,x,y,z,cr.xAxis,px,py,nx,ny,.021*(1-f)+.004,j<=2?bright:dim);
                if(j>1&&j<segments&&random.nextBoolean()){
                    double fork=angle+(random.nextBoolean()?1:-1)*(.45+random.nextDouble());
                    double fx=nx+Math.cos(fork)*size*.23,fy=ny+Math.sin(fork)*size*.23;
                    line(b,m,x,y,z,cr.xAxis,nx,ny,fx,fy,.007,dim);
                    if(random.nextBoolean())line(b,m,x,y,z,cr.xAxis,fx,fy,fx+Math.cos(fork+.3)*size*.13,fy+Math.sin(fork+.3)*size*.13,.004,dim);
                }
                px=nx;py=ny;
            }
        }
    }
    private static void line(VertexConsumer b,Matrix4f m,float x,float y,float z,boolean xAxis,double a,double c,double d,double e,double width,int color){
        double len=Math.hypot(d-a,e-c);if(len<.0001)return;
        double u=-(e-c)/len*width,v=(d-a)/len*width;
        crackVertex(b,m,x,y,z,xAxis,a+u,c+v,color);crackVertex(b,m,x,y,z,xAxis,d+u,e+v,color);
        crackVertex(b,m,x,y,z,xAxis,d-u,e-v,color);crackVertex(b,m,x,y,z,xAxis,a-u,c-v,color);
    }
    private static void crackVertex(VertexConsumer b,Matrix4f m,float x,float y,float z,boolean axis,double u,double v,int col){
        b.vertex(m,x+(axis?0:(float)u),y+(float)v,z+(axis?(float)u:0)).color(col);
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
