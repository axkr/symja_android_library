## StackedListPlot

```
StackedListPlot({data1, data2, ...})
```

> draws each dataset on top of the ones before it, filled down to the one below.

It is `ListLinePlot` with `PlotLayout -> "Stacked"` and `Filling -> {1 -> Axis, 2 -> {1}, ...}`; a `Filling` of your own takes its place.

### Examples

```
>> StackedListPlot({{1, 2, 3, 2}, {2, 1, 2, 3}, {1, 1, 1, 1}})
```

```
>> Cases(StackedListPlot({{1, 2, 1}, {3, 1, 2}}), Line(p_) :> p[[All, 2]], Infinity)
{{1.0,2.0,1.0},{4.0,3.0,3.0}}
```

### Related terms 
[ListLinePlot](ListLinePlot.md), [PlotLayout](PlotLayout.md), [StackedDateListPlot](StackedDateListPlot.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of StackedListPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ComposedPlots.java#L444)
