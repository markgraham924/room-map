import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** World coordinates centred on the first tracked pose. Gravity points along negative Y.
 * Fit four vertical planes in a common orthogonal frame. Do not infer missing walls. */
final class RoomMap {
    record Patch(double x, double y, double z, double normal, double weight) {}
    record Point(double x, double y, double z) {}
    record Sight(String kind, float score, Point camera, Point left, Point right, Point top, Point bottom) {}
    record Fixture(String kind, int side, double centre, double width, double height, double score, int views) {}
    record Plan(double angle, double[] distances, double height, List<Fixture> items) {
        int count() {
            int n = 0;
            for (double d : distances) if (d > 0) n++;
            return n;
        }
        double width() { return distances[1] + distances[3]; }
        double length() { return distances[0] + distances[2]; }
        boolean ready() { return count()==4 && width()>.65 && length()>.65; }
    }

    private final ArrayList<Patch> walls = new ArrayList<>();
    private final ArrayList<Patch> levels = new ArrayList<>();
    private final ArrayList<Sight> sightings = new ArrayList<>();
    private double firstHeading = Double.NaN;
    private static final double STEP = .05;

    void heading(double x, double z) {
        if (Double.isNaN(firstHeading) && Math.hypot(x,z) > .55) firstHeading = Math.atan2(x,-z);
    }

    void wall(double x,double y,double z,double nx,double nz,double weight) {
        if (Math.hypot(x,z)>12 || Math.abs(y)>3) return;
        walls.add(new Patch(x,y,z,Math.atan2(nz,nx),weight));
        if (walls.size()>30000) walls.subList(0,3000).clear();
    }

    void level(double y,double weight) {
        if (Math.abs(y)<.32 || Math.abs(y)>5) return;
        levels.add(new Patch(0,y,0,0,weight));
        if (levels.size()>12000) levels.subList(0,1200).clear();
    }

    synchronized void observe(Sight item) {
        sightings.add(item);
        if (sightings.size()>1200) sightings.subList(0,100).clear();
    }

    // Each vote represents a locally planar depth patch or a tracked ARCore plane.
    // Prefer a substantial outer peak to a nearer sofa, shelf or cupboard.
    private static final class Votes {
        final double[] weights = new double[245], distances = new double[245];
        void add(double distance,double weight) {
            int bin = (int)Math.round(distance/STEP);
            if (bin<4 || bin>=weights.length-2) return;
            weights[bin]+=weight;
            distances[bin]+=weight*distance;
        }
        double select() {
            double best = 0, distance = 0;
            for (int i=3;i<weights.length-1;i++) {
                double weight = weights[i-1]+weights[i]+weights[i+1];
                if (weight<9) continue;
                double position=(distances[i-1]+distances[i]+distances[i+1])/weight;
                double score = Math.sqrt(weight)*Math.min(4,position+.4);
                if (score>best) { best=score; distance=position; }
            }
            return distance;
        }
    }

    Plan fit() {
        double sin=0, cos=0;
        for (Patch p : walls) {
            sin+=p.weight*Math.sin(4*p.normal);
            cos+=p.weight*Math.cos(4*p.normal);
        }
        double angle=Math.atan2(sin,cos)/4;
        if (Double.isFinite(firstHeading)) angle+=Math.rint((firstHeading-angle)/(Math.PI/2))*Math.PI/2;
        double c=Math.cos(angle), s=Math.sin(angle);
        Votes[] votes={new Votes(),new Votes(),new Votes(),new Votes()};
        for (Patch p : walls) {
            double alignment=Math.abs(Math.cos(p.normal-angle));
            double x=c*p.x+s*p.z, z=-s*p.x+c*p.z;
            if (alignment>.96) votes[x>0?1:3].add(Math.abs(x),p.weight);
            if (alignment<.28) votes[z>0?2:0].add(Math.abs(z),p.weight);
        }
        double[] d=Arrays.stream(votes).mapToDouble(Votes::select).toArray();
        Votes floor=new Votes(), ceiling=new Votes();
        for (Patch p : levels) (p.y<0?floor:ceiling).add(Math.abs(p.y),p.weight);
        double below=floor.select(), above=ceiling.select();
        double height=below>0 && above>0 && below+above>1.6 ? below+above : 0;
        Plan plan=new Plan(angle,d,height,new ArrayList<>());
        if (plan.ready()) projectItems(plan);
        return plan;
    }

    private static Point rotate(Point p, double c,double s) {
        return new Point(c*p.x+s*p.z,p.y,-s*p.x+c*p.z);
    }
    private static double outward(Point p,int side) {
        return switch(side) { case 0 -> -p.z; case 1 -> p.x; case 2 -> p.z; default -> -p.x; };
    }
    private static double along(Point p,int side) { return side%2==0 ? p.x : p.z; }

    private static Fixture project(Plan plan, Sight item) {
        double c=Math.cos(plan.angle), s=Math.sin(plan.angle);
        Point origin=rotate(item.camera,c,s);
        Point left=rotate(item.left,c,s), right=rotate(item.right,c,s);
        Point top=rotate(item.top,c,s), bottom=rotate(item.bottom,c,s);
        int wall=-1;
        double nearest=Double.POSITIVE_INFINITY;
        for (int side=0;side<4;side++) {
            double speed=(outward(left,side)+outward(right,side))/2;
            if (speed<=0) continue;
            double t=(plan.distances[side]-outward(origin,side))/speed;
            if (t>.2 && t<nearest) { nearest=t; wall=side; }
        }
        if (wall<0 || nearest>8 || outward(left,wall)<.3 || outward(right,wall)<.3 ||
                outward(top,wall)<.3 || outward(bottom,wall)<.3) return null;
        double range=plan.distances[wall]-outward(origin,wall);
        double a=along(origin,wall)+range*along(left,wall)/outward(left,wall);
        double b=along(origin,wall)+range*along(right,wall)/outward(right,wall);
        double span=wall%2==0 ? plan.width() : plan.length();
        double mid=(a+b)/2+plan.distances[wall%2==0?3:0];
        double w=Math.abs(b-a);
        double h=Math.abs(range*(top.y/outward(top,wall)-bottom.y/outward(bottom,wall)));
        if (w<.15 || h<.12 || w>span+.12 || h>3.6 || mid<0 || mid>span) return null;
        if (item.kind.equals("Door") && h<1.25) return null;
        if (item.kind.equals("Radiator") && (h>2.3 || w>3.2)) return null;
        return new Fixture(item.kind,wall,mid,Math.min(w,span),h,item.score,1);
    }

    private synchronized void projectItems(Plan plan) {
        List<Fixture> candidates=new ArrayList<>();
        for (Sight sight : sightings) {
            Fixture f=project(plan,sight);
            if (f!=null) candidates.add(f);
        }
        candidates.sort(Comparator.comparingDouble(Fixture::score).reversed());
        while (!candidates.isEmpty() && plan.items.size()<32) {
            Fixture best=candidates.remove(0);
            List<Fixture> group=new ArrayList<>();
            group.add(best);
            candidates.removeIf(f -> {
                boolean same=f.side==best.side && f.kind.equals(best.kind) &&
                        Math.abs(f.centre-best.centre)<Math.max(.23,Math.min(best.width,f.width)*.48);
                if (same) group.add(f);
                return same;
            });
            if (group.size()<2 && best.score<.43) continue;
            int middle=group.size()/2;
            double width=group.stream().mapToDouble(Fixture::width).sorted().toArray()[middle];
            double height=group.stream().mapToDouble(Fixture::height).sorted().toArray()[middle];
            double centre=group.stream().mapToDouble(Fixture::centre).sorted().toArray()[middle];
            plan.items.add(new Fixture(best.kind,best.side,centre,width,height,best.score,group.size()));
        }
    }
}
