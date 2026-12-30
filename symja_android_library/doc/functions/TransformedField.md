## TransformedField

```
TransformedField("from" -> "to", f, {x1, x2, ...} -> {y1, y2, ...})
```

> gives the field `f` in the old coordinates `xi` written in the new coordinates `yi`.

A scalar field is written in the new coordinates. A vector field is given by its components in the orthonormal frame of the old chart; the result has the components in the orthonormal frame of the new chart. The frames are known for `"Cartesian"`, `"Polar"`, `"Cylindrical"` and `"Spherical"` coordinates.

### Examples

```
>> TransformedField("Polar" -> "Cartesian", r^3*Cos(t), {r, t} -> {x, y})
x*(x^2+y^2)

>> TransformedField("Cartesian" -> "Polar", x^2 - y^2, {x, y} -> {r, t})
r^2*Cos(2*t)

>> TransformedField("Cartesian" -> "Polar", {x, y}, {x, y} -> {r, t})
{r,0}

>> TransformedField("Polar" -> "Cartesian", {1, 0}, {r, t} -> {x, y})
{x/Sqrt(x^2+y^2),y/Sqrt(x^2+y^2)}

>> TransformedField("Cartesian" -> "Cylindrical", {-y, x, z}, {x, y, z} -> {r, t, h})
{0,r,h}
```

### Related terms 
[CoordinateTransform](CoordinateTransform.md), `CoordinateTransformData`, [Grad](Grad.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TransformedField](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L3036)
