## LegendFunction

```
LegendFunction -> f
```

> is an option of `LineLegend`, `PointLegend` and `SwatchLegend` which says what is drawn behind the legend.

`"Frame"` or `Framed` draws a black frame, `"Panel"` or `Panel` a gray panel, `None` or `Identity` nothing. Without the option the legend gets a light box.

`LegendFunction` has no evaluation of its own.

### Examples

```
>> Plot({Sin(x), Cos(x)}, {x, 0, 6}, PlotLegends -> LineLegend({Red, Blue}, {"sin", "cos"}, LegendFunction -> "Frame"))
```

### Related terms 
[LegendLabel](LegendLabel.md), `LineLegend`, `PlotLegends`
