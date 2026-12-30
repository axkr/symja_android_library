## StackedDateListPlot

```
StackedDateListPlot({series1, series2, ...})
```

> stacks series of `{date, value}` pairs on each other, each filled down to the one below.

The series are summed at equal positions; it takes the options of `DateListPlot`.

### Examples

```
>> StackedDateListPlot({{{{2024, 1, 1}, 1}, {{2024, 2, 1}, 3}, {{2024, 3, 1}, 2}}, {{{2024, 1, 1}, 2}, {{2024, 2, 1}, 2}, {{2024, 3, 1}, 3}}})
```

### Related terms 
[DateListPlot](DateListPlot.md), [StackedListPlot](StackedListPlot.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of StackedDateListPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ComposedPlots.java#L444)
