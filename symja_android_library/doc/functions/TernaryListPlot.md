## TernaryListPlot

```
TernaryListPlot({{a1, b1, c1}, ...})
```

> plots compositions of three parts in a triangle: a point sits at the barycentric position `{a, b, c}/(a + b + c)`, the corners are the pure parts (a bottom right, b at the top, c bottom left).

A grid marks every fifth of each part, and the share of the part an edge leads to is written along it. A list of datasets gets one colour each; `PlotStyle` sets them.

### Examples

```
>> TernaryListPlot({{1, 1, 1}, {1, 2, 3}, {5, 1, 1}, {1, 4, 1}})
```

### Related terms 
[ListPlot](ListPlot.md), `Triangle`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TernaryListPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/SpecialAxesPlots.java#L68)
