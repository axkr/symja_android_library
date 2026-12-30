## GeoBounds

```
GeoBounds(g)
```

> gives `{{latmin, latmax}, {lonmin, lonmax}}` of a `GeoPosition`, a `GeoPath`, `GeoPolygon`, `GeoCircle`, `GeoDisk` or a list of them. Paths and edges are the geodesics between their positions. A list of plain pairs `{lat, lon}` is no location and stays unevaluated.

### Examples

```
>> GeoBounds({GeoPosition({48,11}),GeoPosition({52.5,13.4}),GeoPosition({50.1,8.7})})
{{48.0,52.5},{8.7,13.4}}

>> GeoBounds(GeoDisk({50,10},Quantity(300,"Kilometers")))
{{47.30223,52.69651},{5.81346,14.18654}}
```

### Related terms
[GeoPath](GeoPath.md), [GeoDisk](GeoDisk.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GeoBounds](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeodesicFunctions.java#L511)
