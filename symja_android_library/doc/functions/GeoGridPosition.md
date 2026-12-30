## GeoGridPosition

```
GeoGridPosition(pos, proj)
GeoGridPosition(grid, proj)
```

> gives the coordinates `GeoGridPosition({x, y}, proj)` of a `GeoPosition` in the map projection `proj` centred at latitude and longitude 0, or converts the coordinates `grid` of another projection. `GeoPosition(GeoGridPosition({x, y}, proj))` is the inverse.

The projections and their units:

* `"Equirectangular"` and `"Mercator"`: the sphere of radius `180/Pi`, so that the equirectangular coordinates are the longitude and the latitude in degrees.
* `"Mollweide"`, `"Aitoff"`, `"Hammer"`, `"Orthographic"`, `"Stereographic"`, `"Gnomonic"`, `"LambertAzimuthal"`, `"Sinusoidal"`: the unit sphere.
* `"UTMZone1"` ... `"UTMZone60"`: the transverse Mercator projection of a UTM zone on the WGS84 ellipsoid in meters (scale 0.9996, false easting 500000 meters, no false northing).

### Examples

```
>> GeoGridPosition(GeoPosition({30,60}),"Mercator")
GeoGridPosition({60.0,31.47292},Mercator)

>> GeoGridPosition(GeoPosition({48.1,11.6}),"UTMZone32")
GeoGridPosition({693566.1,5.33068*10^6},UTMZone32)

>> GeoPosition(GeoGridPosition({1.0472,0.549306},"Mercator"))
GeoPosition({0.5492975853407575,1.0472,0.0})
```

### Related terms
[GeoPath](GeoPath.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GeoGridPosition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-astro/src/main/java/org/matheclipse/astro/builtin/GeoPrimitiveFunctions.java#L117)
