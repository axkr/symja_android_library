## GeoNearest

```
GeoNearest({loc1, loc2, ...}, pos)
GeoNearest(locations, pos, n)
```

> gives the locations nearest to `pos` along the geodesics, or the `n` nearest, nearest first. A location is a `GeoPosition`, or a rule `pos -> v` which gives `v`. A list of plain pairs `{lat, lon}` gives the message `GeoNearest::geonear1`.

### Examples

```
>> GeoNearest({GeoPosition({48,11}),GeoPosition({52.5,13.4}),GeoPosition({50.1,8.7})},{51,9},2)
{GeoPosition({50.1,8.7,0.0}),GeoPosition({52.5,13.4,0.0})}

>> GeoNearest({GeoPosition({48,11})->"Munich",GeoPosition({52.5,13.4})->"Berlin",GeoPosition({50.1,8.7})->"Frankfurt"},{51,9})
{Frankfurt}
```

### Related terms
[GeoDistance](GeoDistance.md), [GeoLength](GeoLength.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GeoNearest](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeodesicFunctions.java#L668)
