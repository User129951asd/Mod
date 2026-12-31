package dev.chunkprogression;

/** Axis-separated swept collision with the edge of opened chunks. */
public final class Boundary {
    private Boundary(){}
    public record Motion(double dx,double dz,boolean hitX,boolean hitZ){}
    public interface Grid {boolean isOpen(int x,int z);}
    private static int chunk(double v){return ((int)Math.floor(v))>>4;}
    public static boolean allowed(Grid r,double x,double z,double radius){
        if(!Double.isFinite(x)||!Double.isFinite(z))return false;
        int lx=chunk(x-radius),hx=chunk(x+radius),lz=chunk(z-radius),hz=chunk(z+radius);
        return r.isOpen(lx,lz)&&r.isOpen(lx,hz)&&r.isOpen(hx,lz)&&r.isOpen(hx,hz);
    }
    private static double axis(Grid r,double x,double z,double movement,double rad,boolean alongX){
        if(movement==0)return 0;
        // Small sweeps prevent crossing an enclosed or diagonal closed region in a single update.
        int steps=Math.max(1,Math.min(128,(int)Math.ceil(Math.abs(movement)/.5)));
        double last=0;
        for(int i=1;i<=steps;i++){
            double travel=movement*i/steps;
            if(allowed(r,x+(alongX?travel:0),z+(alongX?0:travel),rad)){last=travel;continue;}
            double a=last,b=travel;
            for(int j=0;j<12;j++){
                double mid=(a+b)*.5;
                if(allowed(r,x+(alongX?mid:0),z+(alongX?0:mid),rad))a=mid;else b=mid;
            }
            return a;
        }
        return movement;
    }
    public static Motion bounce(Grid r,double x,double z,double dx,double dz,double radius){
        // An item already straddling a boundary may move inward; do not freeze such items.
        if(!allowed(r,x,z,radius)){
            if(allowed(r,x+dx,z+dz,radius))return new Motion(dx,dz,false,false);
            if(!r.isOpen(chunk(x),chunk(z)))return new Motion(dx,dz,false,false);
        }
        // A player whose box is already on the seam must be able to step back or slide.
        if(!allowed(r,x,z,radius)&&r.isOpen(chunk(x),chunk(z))){
            double centerX=16*chunk(x)+8,centerZ=16*chunk(z)+8;
            double ax=dx,az=dz;
            if(!allowed(r,x+dx,z,radius)&&(x-centerX)*dx>0&&Math.abs(x+dx-centerX)>8-radius)ax=0;
            if(!allowed(r,x+ax,z+dz,radius)&&(z-centerZ)*dz>0&&Math.abs(z+dz-centerZ)>8-radius)az=0;
            return new Motion(ax,az,dx!=ax,dz!=az);
        }
        double ax=axis(r,x,z,dx,radius,true);
        double az=axis(r,x+ax,z,dz,radius,false);
        return new Motion(ax,az,Math.abs(dx-ax)>1e-7,Math.abs(dz-az)>1e-7);
    }
}
