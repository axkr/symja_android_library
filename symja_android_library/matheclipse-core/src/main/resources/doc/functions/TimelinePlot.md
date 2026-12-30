## TimelinePlot

```
TimelinePlot({date1, date2, ...})
```

> marks dates as points on a time axis, with the dates along the bottom of the frame.

`Labeled(date, label)` writes a label above its point, `Interval({date1, date2})` is a bar above the axis; bars and labels are stacked on levels so they don't overlap. An association `<|label -> date, ...|>` labels its dates.

### Examples

```
>> TimelinePlot({Labeled({2000, 1, 1}, "start"), Labeled({2003, 6, 1}, "middle"), Labeled(Interval({{2001, 1, 1}, {2002, 6, 1}}), "phase"), {2008, 1, 1}})
```

### Related terms 
[DateListPlot](DateListPlot.md), [Interval](Interval.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TimelinePlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/SpecialAxesPlots.java#L185)
