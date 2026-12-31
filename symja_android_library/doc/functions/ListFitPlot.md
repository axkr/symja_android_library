## ListFitPlot

```
ListFitPlot(data)
```

> draws the data with the least squares line through it.

The data are `{x, y}` pairs or values at the positions `1, 2, ...`; the line runs over the range of the data, in the colour of the points. Only options may follow the data.

### Examples

```
>> ListFitPlot({{1, 2.1}, {2, 3.9}, {3, 6.2}, {4, 7.8}, {5, 10.1}})
```

### Related terms 
[Fit](Fit.md), [ListPlot](ListPlot.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ListFitPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ComposedPlots.java#L495)
