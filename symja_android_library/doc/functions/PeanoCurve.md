## PeanoCurve

```
PeanoCurve(n)
```

> gives the Peano curve of order `n` as a `Line` through the cells `{x, y}` of the `3^n x 3^n` grid.

The curve starts at `{0, 0}`, runs back and forth in rows of three and ends at `{3^n - 1, 3^n - 1}`. The order runs from 1 to 6; a larger order prints the `maxorder` message. `PeanoCurve(n, DataRange -> {{xmin, xmax}, {ymin, ymax}})` maps the grid onto the rectangle.

### Examples

```
>> PeanoCurve(1)
Line({{0,0},{1,0},{2,0},{2,1},{1,1},{0,1},{0,2},{1,2},{2,2}})

>> Graphics(PeanoCurve(3))
```

### Related terms
[HilbertCurve](HilbertCurve.md), [SierpinskiCurve](SierpinskiCurve.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PeanoCurve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/CurvePlots.java#L328)
