## AxisObject

```
AxisObject(Line({p1, p2, ...}), {tmin, tmax})
```

> is a graphics primitive for an axis along the line, with ticks and labels for the values `tmin` ... `tmax` spread evenly over its length.

```
AxisObject(Line({p1, p2, ...}))
```

> labels the arc length from the start of the line.

The ticks stand above the line (left of a vertical one) and the labels below it, whichever way the line runs. The options `AxisStyle` and `BaseStyle` style the line, `TicksStyle` the ticks; `TickLabels -> None` and `Ticks -> None` leave out the labels or the ticks.

`AxisObject` has no evaluation of its own.

### Examples

```
>> AxisObject(Line({{0, 1}, {5, 1}}), {0, 50})
AxisObject(Line({{0,1},{5,1}}),{0,50})
```

```
>> Graphics({Red, AxisObject(Line({{0, 0}, {3, 0}}), {0, 30})}, ImagePadding -> 30)
```

### Related terms 
`Line`, `Ticks`, [FullGraphics](FullGraphics.md)
