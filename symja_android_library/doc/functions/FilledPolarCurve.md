## FilledPolarCurve

```
FilledPolarCurve(r, {t, tmin, tmax})
```

> is the area the radius `r` sweeps from `tmin` to `tmax`.

```
FilledPolarCurve(r, t)
```

> is the area of a full turn, `t` from `0` to `2*Pi`.

The area is drawn as a polygon from the pole along the curve.

### Examples

```
>> FilledPolarCurve(1 + Sin(t)/2, t)
FilledPolarCurve(1+Sin(t)/2,t)
```

```
>> Graphics({Orange, FilledPolarCurve(Sin(2*t), {t, 0, 2*Pi})})
```

### Related terms 
[PolarCurve](PolarCurve.md), [Polygon](Polygon.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FilledPolarCurve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GraphicsDirectiveFunctions.java#L72)
