## PolarAxesOrigin

```
PolarAxesOrigin -> {theta, r}
```

> is an option of `PolarPlot` which draws the radial axis along the ray at angle `theta` and the angular axis as a circle at radius `r`.

It takes effect with `PolarAxes -> True`. Without it the distances are written along the positive x axis.

`PolarAxesOrigin` has no evaluation of its own.

### Examples

```
>> PolarPlot(1 + Cos(t), {t, 0, 2*Pi}, PolarAxes -> True, PolarAxesOrigin -> {Pi/4, 1})
```

### Related terms 
[PolarPlot](PolarPlot.md), `PolarAxes`
