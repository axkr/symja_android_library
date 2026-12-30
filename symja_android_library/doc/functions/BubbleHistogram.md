## BubbleHistogram

```
BubbleHistogram({{x1, y1}, ...})
```

> counts the points in the cells of a grid and draws a bubble at the mean of the points of each cell which holds any.

```
BubbleHistogram(data, {d})
```

> uses cells of width `d` in both directions; `{dx, dy}` gives each direction its own.

The cells start at the multiples of the width; along an axis whose coordinates are all multiples of the width they are centred on them. The radius of a bubble grows linearly with its count, from a tenth to half of the cell width, and its colour runs from blue (fewest points) over red to yellow (most points). `ChartStyle` gives one colour for all bubbles, or a list of colours taken in turn. The plot range is the extent of the cells. By default the width is a round number giving about `1 + log2(n)` cells along each axis.

### Examples

```
>> BubbleHistogram({{1, 2}, {1, 2}, {3, 4}, {3, 4}, {3, 4}, {5, 1}}, {1})
```

### Related terms 
[BubbleChart](BubbleChart.md), `Histogram3D`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BubbleHistogram](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ChartExtras.java#L339)
