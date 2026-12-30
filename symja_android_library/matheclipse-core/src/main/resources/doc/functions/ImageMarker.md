## ImageMarker

```
ImageMarker(image)
```

> is a plot marker which draws `image` (an `Image` or a `Graphics`) at each point.

```
ImageMarker(image, size)
```

> draws it `size` printer's points wide (default `12`); `Scaled(s)` is a fraction of the picture's width.

Use it as the value of `PlotMarkers`.

`ImageMarker` has no evaluation of its own.

### Examples

```
>> ListPlot({1, 4, 9, 16}, PlotMarkers -> {ImageMarker(Graphics({Red, Disk()}), 14)})
```

### Related terms 
`PlotMarkers`, [ListPlot](ListPlot.md), `Inset`
