## HilbertCurve

```
HilbertCurve(n)
```

> gives the Hilbert curve of order `n` as a `Line` through the cells `{x, y}` of the `2^n x 2^n` grid, `0 <= x, y < 2^n`.

The curve starts at `{0, 0}` and ends at `{2^n - 1, 0}`; neighbouring points are next to each other on the grid. The order runs from 1 to 10; a larger order prints the `maxorder` message. `HilbertCurve(n, DataRange -> {{xmin, xmax}, {ymin, ymax}})` maps the grid onto the rectangle.

### Examples

```
>> HilbertCurve(1)
Line({{0,0},{0,1},{1,1},{1,0}})

>> Graphics(HilbertCurve(4))
```

### Related terms
[PeanoCurve](PeanoCurve.md), [SierpinskiCurve](SierpinskiCurve.md), [KochCurve](KochCurve.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of HilbertCurve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/CurvePlots.java#L216)
