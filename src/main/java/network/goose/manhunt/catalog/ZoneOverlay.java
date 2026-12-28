package network.goose.manhunt.catalog;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Transform world segments once, clip in screen space before generating any dashes. */
final class ZoneOverlay {
    private final GuiGraphicsExtractor g;
    private final double ox,oy,worldX,worldZ,c,s,w,h;
    private final boolean circle;
    private final double miniScale;

    ZoneOverlay(GuiGraphicsExtractor g,double ox,double oy,double worldX,double worldZ,
                double scale,double rotation,double w,double h,boolean circle,double miniScale){
        this.miniScale=miniScale;
        this.g=g;this.ox=ox;this.oy=oy;this.worldX=worldX;this.worldZ=worldZ;
        c=Math.cos(rotation)*scale;s=Math.sin(rotation)*scale;
        this.w=w;this.h=h;this.circle=circle;
    }
    void paint(BattleMap.View v,double px,double pz){
        square(v.x(),v.z(),v.radius(),0xffff4141);
        if(v.goalRadius()>0){
            square(v.goalX(),v.goalZ(),v.goalRadius(),0xffca62ff);
            if(Math.max(Math.abs(px-v.goalX()),Math.abs(pz-v.goalZ()))>v.goalRadius())
                line(px,pz,v.goalX(),v.goalZ(),0xffffffff,true);
        }
    }
    private void square(double x,double z,double r,int color){
        line(x-r,z-r,x+r,z-r,color,false);line(x+r,z-r,x+r,z+r,color,false);
        line(x+r,z+r,x-r,z+r,color,false);line(x-r,z+r,x-r,z-r,color,false);
    }
    private void line(double x,double z,double endX,double endZ,int color,boolean dashed){
        double a=(x-worldX)*c-(z-worldZ)*s,b=(x-worldX)*s+(z-worldZ)*c;
        double dx=(endX-x)*c-(endZ-z)*s,dy=(endX-x)*s+(endZ-z)*c;
        double len=Math.hypot(dx,dy);
        if(!(len>.01))return;
        dx/=len;dy/=len;
        double lo=0,hi=len;
        if(circle){
            double projection=-a*dx-b*dy,cross=a*dy-b*dx;
            double rr=w*w-cross*cross;
            if(rr<=0)return;
            lo=Math.max(lo,projection-Math.sqrt(rr));hi=Math.min(hi,projection+Math.sqrt(rr));
        }else{
            if(Math.abs(dx)<1e-9){if(Math.abs(a)>w)return;}
            else{lo=Math.max(lo,-a/dx-w/Math.abs(dx));hi=Math.min(hi,-a/dx+w/Math.abs(dx));}
            if(Math.abs(dy)<1e-9){if(Math.abs(b)>h)return;}
            else{lo=Math.max(lo,-b/dy-h/Math.abs(dy));hi=Math.min(hi,-b/dy+h/Math.abs(dy));}
        }
        if(!(hi>lo))return;
        var pose=g.pose();pose.pushMatrix();
        try{
            pose.translate((float)(ox+a+lo*dx),(float)(oy+b+lo*dy));
            pose.rotate((float)Math.atan2(dy,dx));
            if(miniScale>0){
                // Two physical pixels for the border regardless of the GUI multiplier.
                pose.scale(1f,(float)(1/miniScale));
            }
            int width=(int)Math.ceil(hi-lo);
            if(dashed){
                for(int i=-(int)(lo%9);i<width;i+=9)if(i+5>0){
                    int start=Math.max(0,i),end=Math.min(i+5,width);
                    if(miniScale>0){
                        g.fill(start,-2,end,2,0x99000000);g.fill(start,-1,end,1,color);
                    }else{
                        g.fill(start,-1,end,2,0xc0000000);g.fill(start,0,end,1,color);
                    }
                }
            }else g.fill(0,-1,width,1,color);
        }finally{pose.popMatrix();}
    }
}
