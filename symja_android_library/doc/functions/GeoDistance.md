## GeoDistance

```
GeoDistance({latitude1,longitude1}, {latitude2,longitude2})
```

> returns the length of the geodesic of the GRS80 ellipsoid between two positions in miles.

```
GeoDistance({pos1, pos2, ...})
```

> returns the length of the geodesics from one position to the next.

See
* [Wikipedia - Geodesics on an ellipsoid](https://en.wikipedia.org/wiki/Geodesics_on_an_ellipsoid)
* [Wikipedia - Geographical_distance]( https://en.wikipedia.org/wiki/Geographical_distance)
 
### Examples

Calculate the distance between Oslo and Berlin in miles:

```
>> GeoDistance({59.914, 10.752}, {52.523, 13.412})
Quantity(521.4299,"Miles")
```

Calculate the distance between Oslo and Berlin in kilometers:

```
>> UnitConvert(GeoDistance({59.914, 10.752}, {52.523, 13.412}), "km") 
Quantity(839.1601,"Kilometers")
```

From Oslo over Berlin to Munich:

```
>> GeoDistance({{59.914, 10.752}, {52.523, 13.412}, {48.137, 11.575}})
Quantity(835.2613,"Miles")
```

### Related terms
[GeoDirection](GeoDirection.md), [GeoLength](GeoLength.md), `GeoPosition`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GeoDistance](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeodesicFunctions.java#L603)
