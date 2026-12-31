## SierpinskiCurve

```
SierpinskiCurve(n)
```

> gives the closed Sierpinski curve of order `n` as a `Line` of integer points.

The curve is made of diagonal steps `{±32, ±32}` and straight steps of length 64; it starts and ends at `{0, 0}`. The order runs from 1 to 8; a larger order prints the `maxorder` message. `SierpinskiCurve(n, DataRange -> {{xmin, xmax}, {ymin, ymax}})` maps the bounding square of the curve onto the rectangle.

### Examples

```
>> Length(First(SierpinskiCurve(1)))
17

>> Graphics(SierpinskiCurve(3))
```

### Related terms
[HilbertCurve](HilbertCurve.md), [PeanoCurve](PeanoCurve.md), [KochCurve](KochCurve.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SierpinskiCurve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/CurvePlots.java#L386)
