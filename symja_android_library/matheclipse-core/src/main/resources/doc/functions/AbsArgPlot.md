## AbsArgPlot

```
AbsArgPlot(f, {x, xmin, xmax})
```

> plots `Abs(f)` over the real variable `x` and colors the curve by `Arg(f)`.

The colors run once round the hue circle: the curve is red where `f` is positive and cyan where it is negative.

### Examples

```
>> AbsArgPlot(x^3 - x, {x, -2, 2})

>> Union(Cases(AbsArgPlot(x + 2, {x, 0, 1}), _Hue, Infinity))
{Hue(0.0,0.75,0.9)}
```

### Related terms
[ReImPlot](ReImPlot.md), `ComplexPlot`, [Plot](Plot.md), [AbsArg](AbsArg.md), [Arg](Arg.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AbsArgPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ComplexFunctionPlots.java#L79)
