## GeoDestination

```
GeoDestination(pos, {d, az})
```

> gives the position reached from `pos` along the geodesic of the GRS80 ellipsoid with the initial bearing `az` (degrees or an angle quantity) after the distance `d` (meters or a length quantity).

### Examples

```
>> GeoDestination({0,0},{Quantity(111.32,"Kilometers"),90})
GeoPosition({0.0,1.0000045742818509,0.0})
```

### Related terms
[GeoDirection](GeoDirection.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GeoDestination](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeodesicFunctions.java#L565)
