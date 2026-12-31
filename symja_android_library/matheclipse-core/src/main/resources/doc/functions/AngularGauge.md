## AngularGauge

```
AngularGauge(value, {min, max})
```

> draws a round dial whose scale runs clockwise from `min` at the lower left (240 degrees) through 300 degrees to `max` at the lower right, with a needle at `value`.

The range defaults to `{0, 1}`; a decreasing range is sorted. A list of values draws an indicator for each, red, blue and then the plot colours; a value which is no number draws the gauge without one. `GaugeStyle` gives the colours of the indicators, `ScaleDivisions -> n` puts the ticks at about `n` steps of a round width (more than 1000 give the automatic ticks) (`None` draws no ticks; by default the ticks sit at round values, with minor ticks between them), `ScaleRanges -> {{a, b}, ...}` marks ranges along the scale in red, and `GaugeLabels -> "Value"` writes the first value in a gray box below the hub (any other expression is written as it is).

### Examples

```
>> AngularGauge(5.5, {0, 10})
```

```
>> AngularGauge({3, 7}, {0, 10}, ScaleRanges -> {{8, 10}}, GaugeLabels -> "Value")
```

### Related terms 
[HorizontalGauge](HorizontalGauge.md), [ThermometerGauge](ThermometerGauge.md), `VerticalGauge`, `BulletGauge`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AngularGauge](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/Gauges.java#L307)
