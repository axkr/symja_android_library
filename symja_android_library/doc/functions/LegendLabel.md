## LegendLabel

```
LegendLabel -> label
```

> is an option of `LineLegend`, `PointLegend` and `SwatchLegend` which writes `label` as the title above the entries.

`LegendLabel` has no evaluation of its own.

### Examples

```
>> Plot({Sin(x), Cos(x)}, {x, 0, 6}, PlotLegends -> LineLegend({Red, Blue}, {"sin", "cos"}, LegendLabel -> "curves"))
```

### Related terms 
[LegendFunction](LegendFunction.md), `LineLegend`, `PlotLegends`
