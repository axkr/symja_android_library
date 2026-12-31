## Longitude

```
Longitude(pos)
```

> gives the longitude of a `GeoPosition` or of a list `{lat, lon}` as a quantity of angular degrees.

### Examples

```
>> Longitude(GeoPosition({48.1,11.6}))
Quantity(11.6,"AngularDegrees")
```

### Related terms
[Latitude](Latitude.md), [LatitudeLongitude](LatitudeLongitude.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Longitude](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeodesicFunctions.java#L330)
