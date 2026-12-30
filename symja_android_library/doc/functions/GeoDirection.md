## GeoDirection

```
GeoDirection(pos1, pos2)
```

> gives the initial bearing of the geodesic of the GRS80 ellipsoid from `pos1` to `pos2` in angular degrees clockwise from north, `-180 < az <= 180`; `180` for two equal positions.

### Examples

```
>> GeoDirection({48,11},{52.5,13.4})
Quantity(17.96289,"AngularDegrees")
```

### Related terms
[GeoDestination](GeoDestination.md), [GeoDistance](GeoDistance.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GeoDirection](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeodesicFunctions.java#L537)
