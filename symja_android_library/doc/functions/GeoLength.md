## GeoLength

```
GeoLength(GeoPath({pos1, pos2, ...}))
```

> gives the length in miles of the geodesics of the GRS80 ellipsoid from one position of the path to the next.

```
GeoLength(GeoPath({pos1, pos2, ...}, "Rhumb"))
```

> gives the length of the rhumb lines, the lines of constant bearing, from one position to the next.

### Examples

```
>> GeoLength(GeoPath({{0,0},{0,1},{1,1}}))
Quantity(137.8785,"Miles")

>> GeoLength(GeoPath({{48,11},{52.5,13.4}},"Rhumb"))
Quantity(328.6781,"Miles")
```

### Related terms
[GeoPath](GeoPath.md), [GeoDistance](GeoDistance.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GeoLength](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeodesicFunctions.java#L633)
