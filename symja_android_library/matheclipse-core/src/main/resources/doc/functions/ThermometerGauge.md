## ThermometerGauge

```
ThermometerGauge(value, {min, max})
```

> draws a thermometer whose red liquid rises from the bulb to `value`, with the scale from `min` to `max` on its left.

The range defaults to `{0, 1}`; a decreasing range is sorted. A list of values draws an indicator for each, red, blue and then the plot colours; a value which is no number draws the gauge without one. `GaugeStyle` gives the colours of the indicators, `ScaleDivisions -> n` puts the ticks at about `n` steps of a round width (more than 1000 give the automatic ticks) (`None` draws no ticks; by default the ticks sit at round values, with minor ticks between them), `ScaleRanges -> {{a, b}, ...}` marks ranges along the scale in red, and `GaugeLabels -> "Value"` writes the first value in a gray box right of the tube at the height of the liquid, or at the bottom of the scale without a value (any other expression is written as it is).

### Examples

```
>> ThermometerGauge(37, {30, 45})
```

```
>> ThermometerGauge(4, {0, 10}, GaugeLabels -> "Value", ScaleDivisions -> 5)
```

### Related terms 
[AngularGauge](AngularGauge.md), `VerticalGauge`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ThermometerGauge](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/Gauges.java#L426)
