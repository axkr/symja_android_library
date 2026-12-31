## HorizontalGauge

```
HorizontalGauge(value, {min, max})
```

> draws a horizontal scale line from `min` to `max` with a triangle marker above it at `value`.

The range defaults to `{0, 1}`; a decreasing range is sorted. A list of values draws an indicator for each, red, blue and then the plot colours; a value which is no number draws the gauge without one. `GaugeStyle` gives the colours of the indicators, `ScaleDivisions -> n` puts the ticks at about `n` steps of a round width (more than 1000 give the automatic ticks) (`None` draws no ticks; by default the ticks sit at round values, with minor ticks between them), `ScaleRanges -> {{a, b}, ...}` marks ranges along the scale in red, and `GaugeLabels -> "Value"` writes the first value in a gray box right of the scale (any other expression is written as it is).

### Examples

```
>> HorizontalGauge(5.5, {0, 10})
```

```
>> HorizontalGauge({0.3, 0.7}, ScaleRanges -> {0.8, 1})
```

### Related terms 
[AngularGauge](AngularGauge.md), `VerticalGauge`, `BulletGauge`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of HorizontalGauge](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/Gauges.java#L383)
