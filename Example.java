/** Construct a synthetic room. Units are metres. */
public final class Example {
    public static void main(String[] args) {
        RoomMap room = new RoomMap();
        room.heading(0, -1);
        room.wall(0, 0, -2.2, 0, -1, 45);
        room.wall(1.7, 0, 0, 1, 0, 45);
        room.wall(0, 0, 2.8, 0, 1, 45);
        // A small patch of furniture should not close the room.
        room.wall(-0.8, 0, 0, -1, 0, 4);
        if (room.fit().ready()) throw new AssertionError("Missing wall");
        System.out.println("Three walls observed. Waiting for a fourth.");

        room.wall(-2.3, 0, 0, -1, 0, 45);
        room.level(-1.42, 30);
        if (room.fit().height() != 0) throw new AssertionError("Missing ceiling");
        room.level(1.08, 30);
        RoomMap.Plan plan = room.fit();
        if (!plan.ready()) throw new AssertionError("Incomplete plan");
        System.out.printf(java.util.Locale.ROOT, "%.2f m × %.2f m, height %.2f m%n",
                plan.width(), plan.length(), plan.height());
    }
}
