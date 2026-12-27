# Room Map

How much of a room can a phone reconstruct before it has seen all four walls? This is the geometry from my Android survey prototype, separated from the camera and tracking code. It runs offline with Java 17 or later.

```sh
javac -encoding UTF-8 -d out RoomMap.java Example.java RoomMapCheck.java
java -cp out Example
java -cp out RoomMapCheck
```

The example starts with three wall observations and a weak return from furniture. The plan stays incomplete. Adding the fourth wall, floor and ceiling produces a synthetic 4 × 5 m room with a height of 2.5 m.

## How the fit works

1. The origin is inside the room. Y points up. Each wall observation supplies a position in metres, a horizontal normal and a positive weight.
2. Averaging four times the wall angles brings perpendicular walls into the same orientation. The first heading resolves the quarter-turn ambiguity.
3. A weighted vote in 5 cm bins estimates the distance to each wall. An isolated weak return cannot supply the missing wall. Floor and ceiling are estimated independently.
4. Camera rays intersect the fitted walls. Nearby detections of the same kind on one wall are grouped. The regression test rotates the room through five headings and checks that three views resolve to one window.

Only use width and length when `ready()` is true. A zero height means the vertical fit is incomplete. The model assumes a rectangular room and consistent tracking. Angled walls, mirrors and tracking drift can produce misleading estimates. The tests exercise the maths with invented observations. They do not establish real-world measurement accuracy.

[Project notes and interactive example](https://portfolio-924924.web.app/#room-map)
