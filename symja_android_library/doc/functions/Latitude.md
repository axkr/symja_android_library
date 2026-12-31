## Latitude

```
Latitude(pos)
```

> gives the latitude of a `GeoPosition` or of a list `{lat, lon}` as a quantity of angular degrees; the coordinates of a list stay exact. A list of positions gives the list of their latitudes; anything else gives the message `Latitude::invloc`.

### Examples

```
>> Latitude({48,11})
Quantity(48,"AngularDegrees")

>> Latitude({{48,11},{52,13}})
{Quantity(48,"AngularDegrees"),Quantity(52,"AngularDegrees")}
```

### Related terms
[Longitude](Longitude.md), [LatitudeLongitude](LatitudeLongitude.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Latitude](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeodesicFunctions.java#L316)
