public final class RoomMapCheck {
    static RoomMap.Point rotate(double a,double x,double y,double z) {
        return new RoomMap.Point(Math.cos(a)*x-Math.sin(a)*z,y,Math.sin(a)*x+Math.cos(a)*z);
    }

    public static void main(String[] args) {
        for (double a : new double[]{0,.54,1.22,-2.78,2.9}) {
            RoomMap map=new RoomMap();
            map.heading(Math.sin(a),-Math.cos(a));
            for (int i=0;i<4;i++) {
                if (map.fit().ready()) throw new AssertionError("Unobserved wall");
                double theta=i*Math.PI/2;
                RoomMap.Point p=rotate(a,Math.sin(theta),0,-Math.cos(theta));
                double d=new double[]{2.2,1.7,2.8,2.3}[i];
                map.wall(d*p.x(),0,d*p.z(),p.x(),p.z(),45);
            }
            map.level(-1.42,30);
            map.level(1.08,30);
            for (int f=0;f<3;f++) {
                double x=f*.1;
                map.observe(new RoomMap.Sight("Window",.37f,rotate(a,x,0,0),
                        rotate(a,(-.5-x)/2.2,0,-1),rotate(a,(.7-x)/2.2,0,-1),
                        rotate(a,(.1-x)/2.2,.3,-1),rotate(a,(.1-x)/2.2,-.2,-1)));
            }
            RoomMap.Plan plan=map.fit();
            if (!plan.ready() || Math.abs(plan.width()-4)>.001 || Math.abs(plan.length()-5)>.001 ||
                    plan.height()!=2.5 || plan.items().size()!=1) throw new AssertionError(plan.toString());
            RoomMap.Fixture window=plan.items().get(0);
            if (window.side()!=0 || Math.abs(window.width()-1.2)>.001 || Math.abs(window.centre()-2.4)>.001 ||
                    Math.abs(window.height()-1.1)>.001 || window.views()!=3) throw new AssertionError(window.toString());
        }
        System.out.println("Five room rotations and merged window positions passed");
    }
}
