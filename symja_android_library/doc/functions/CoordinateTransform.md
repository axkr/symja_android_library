## CoordinateTransform

```
CoordinateTransform("from" -> "to", p)
```

> gives the coordinates in the chart `"to"` of the point with the coordinates `p` in the chart `"from"`.

```
CoordinateTransform("from" -> "to", {p1, p2, ...})
```

> transforms each point.

The charts are those of `CoordinateTransformData`: `"Cartesian"`, `"Polar"`, `"Cylindrical"`, `"Spherical"`, ... Spherical and cylindrical coordinates are converted directly; another map between two charts that are not Cartesian goes through the Cartesian coordinates.

### Examples

```
>> CoordinateTransform("Polar" -> "Cartesian", {2, Pi/3})
{1,Sqrt(3)}

>> CoordinateTransform("Cartesian" -> "Polar", {u, v})
{Sqrt(u^2+v^2),ArcTan(u,v)}

>> CoordinateTransform("Cartesian" -> "Spherical", {1, 1, Sqrt(2)})
{2,Pi/4,Pi/4}

>> CoordinateTransform("Cylindrical" -> "Cartesian", {{1, 0, 2}, {2, Pi/2, -1}})
{{1,0,2},{0,2,-1}}

>> CoordinateTransform("Spherical" -> "Cylindrical", {r, t, p})
{r*Sin(t),p,r*Cos(t)}
```

### Related terms 
`CoordinateTransformData`, [TransformedField](TransformedField.md), [FromPolarCoordinates](FromPolarCoordinates.md), [ToPolarCoordinates](ToPolarCoordinates.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CoordinateTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L2974)
