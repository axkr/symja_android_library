## PolarCurve

```
PolarCurve(r, {t, tmin, tmax})
```

> is a graphics primitive for the curve with radius `r` at angle `t`, for `t` from `tmin` to `tmax`.

The renderers sample the curve the way `PolarPlot` does and draw it as a line; a stretch where `r` has no real value breaks the curve.

### Examples

```
>> PolarCurve(2 + Sin(3*t), {t, 0, 2*Pi})
PolarCurve(2+Sin(3*t),{t,0,2*Pi})
```

```
>> Graphics({Blue, PolarCurve(1 + Cos(t), {t, 0, 2*Pi})}, Axes -> True)
```

### Related terms 
[FilledPolarCurve](FilledPolarCurve.md), [PolarPlot](PolarPlot.md), `Line`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PolarCurve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GraphicsDirectiveFunctions.java#L72)
