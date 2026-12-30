## GeoPositionENU

```
GeoPositionENU({e, n, u}, ref)
```

> a position given by its east, north and up offsets in meters from the reference position `ref`.

```
GeoPositionENU(pos, ref)
```

> converts a `GeoPosition` or `GeoPositionXYZ` to local east-north-up coordinates about `ref`.

The axes are those of the plane tangent to the GRS80 ellipsoid of the datum `"ITRF00"` at `ref`: a point on the surface
some distance away lies below that plane, because the Earth curves away from it.
`GeoPosition(GeoPositionENU(...))` and `GeoPositionXYZ(GeoPositionENU(...))` convert back.

See
* [Wikipedia - Local tangent plane coordinates](https://en.wikipedia.org/wiki/Local_tangent_plane_coordinates)

### Examples

```
>> ref = GeoPosition({51.32, 9.49, 150});

>> Chop(First(GeoPositionENU(GeoPosition({51.32, 9.49, 1150}), ref)), 1*^-6)
{0,0,1000.0}

>> Round(First(GeoPositionENU(GeoPosition({0, 0.001}), GeoPosition({0, 0}))), 0.001)
{111.319,0.0,-0.001}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GeoPositionENU](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeodesyFunctions.java#L329)
