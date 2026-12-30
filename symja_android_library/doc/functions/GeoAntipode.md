## GeoAntipode

```
GeoAntipode(pos)
```

> gives the point opposite `pos` on the Earth: the latitude negated and the longitude turned by 180 degrees into `-180 < lon <= 180`.

### Examples

```
>> GeoAntipode({48,11})
{-48,-169}
```

### Related terms
[GeoDestination](GeoDestination.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GeoAntipode](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeodesicFunctions.java#L361)
