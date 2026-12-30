## GeoPath

```
GeoPath({pos1, pos2, ...})
```

> is the path along the geodesics from one position to the next. `GeoGraphics` draws it; `GeoLength` gives its length.

```
GeoPath({pos1, pos2, ...}, "Rhumb")
```

> is the path along the rhumb lines, the lines of constant bearing.

Without `GeoCenter` and `GeoRange` options `GeoGraphics` shows the area of its primitives: their bounds widened by a tenth, in the `"Mercator"` projection. The resulting `Graphics` carries the options `GeoCenter`, `GeoProjection` and `GeoRange`; a range `{{latmin, latmax}, {lonmin, lonmax}}` can also be given.

`GeoPath` has no evaluation of its own.

### Examples

```
>> GeoLength(GeoPath({{48,11},{52.5,13.4}}))
Quantity(328.6639,"Miles")
```

### Related terms
[GeoPolygon](GeoPolygon.md), [GeoLength](GeoLength.md)
