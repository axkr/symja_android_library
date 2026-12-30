## ChartElementData

```
ChartElementData(chart)
```

> gives the named `ChartElementFunction` values Symja draws for `chart`.

```
ChartElementData()
```

> gives the names of the charts. Another chart prints the `notent` message.

### Examples

```
>> ChartElementData("DistributionChart")
{Density,HistogramDensity,Quantile}
```

```
>> ChartElementData(BubbleChart)
{Bubble,NoiseBubble}
```

### Related terms 
[BarChart](BarChart.md), [BubbleChart](BubbleChart.md), `DistributionChart`, `SectorChart3D`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ChartElementData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ChartExtras.java#L667)
