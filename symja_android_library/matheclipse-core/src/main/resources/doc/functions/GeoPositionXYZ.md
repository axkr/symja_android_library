## GeoPositionXYZ

```
GeoPositionXYZ({x, y, z})
GeoPositionXYZ({x, y, z}, datum)
```

> a position given by its Earth-centred, Earth-fixed Cartesian coordinates in meters, in the datum `"ITRF00"` unless another one is given.

```
GeoPositionXYZ(pos)
```

> converts a `GeoPosition` or `GeoPositionENU` to Cartesian coordinates.

A `GeoPosition` is in the datum `"ITRF00"`, on the GRS80 ellipsoid; a transformation to another
datum is not available. `GeoPosition(GeoPositionXYZ(...))` converts back to latitude, longitude and
altitude, on the ellipsoid of the datum of the Cartesian position. The datums are the reference
ellipsoids of `GeodesyData`, for example `"WGS84"`, `"GRS80"` or `"ITRF00"`.

See
* [Wikipedia - Earth-centered, Earth-fixed coordinate system](https://en.wikipedia.org/wiki/Earth-centered,_Earth-fixed_coordinate_system)

### Examples

```
>> GeoPositionXYZ(GeoPosition({90, 0}))[[1, 3]]
6.35675*10^6

>> GeoPosition(GeoPositionXYZ({0, 6378237, 0}, "WGS84"))
GeoPosition({0.0,90.0,100.0})

>> GeoPositionXYZ(GeoPosition({0, 0}), "WGS84")
GeoPositionXYZ: No direct transformation between datums ITRF00 and WGS84 is available.
GeoPositionXYZ(GeoPosition({0.0,0.0,0.0}),WGS84)
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GeoPositionXYZ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeodesyFunctions.java#L285)
