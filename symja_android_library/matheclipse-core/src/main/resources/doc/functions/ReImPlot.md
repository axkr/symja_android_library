## ReImPlot

```
ReImPlot(f, {x, xmin, xmax})
```

> plots the real part and the imaginary part of `f` over the real variable `x`.

```
ReImPlot({f1, f2, ...}, {x, xmin, xmax})
```

> plots the real and imaginary parts of several functions.

Both parts of a function have the same color, and the imaginary part is dashed, unless `PlotStyle` is given.

### Examples

```
>> ReImPlot(Exp(I*x), {x, 0, 2*Pi})

>> Length(Cases(ReImPlot(Exp(I*x), {x, 0, 2*Pi}), _Line, Infinity))
2
```

### Related terms
[AbsArgPlot](AbsArgPlot.md), `ComplexPlot`, [Plot](Plot.md), [ReIm](ReIm.md), [Re](Re.md), [Im](Im.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ReImPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ComplexFunctionPlots.java#L33)
