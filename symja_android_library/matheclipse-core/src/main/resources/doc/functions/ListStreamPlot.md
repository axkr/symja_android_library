## ListStreamPlot

```
ListStreamPlot({{{x1, y1}, {vx1, vy1}}, ...})
```

> draws the streamlines of a vector field given at points, interpolated linearly between them.

```
ListStreamPlot({{v11, v12, ...}, ...})
```

> takes an array of vectors; entry `(j, i)` sits at `{i, j}`, or spread over `DataRange -> {{xmin, xmax}, {ymin, ymax}}`.

The `StreamPlot` options `StreamPoints`, `StreamStyle`, `StreamScale` and `StreamColorFunction` apply.

### Examples

```
>> ListStreamPlot(Flatten(Table({{x, y}, {y, Sin(x)}}, {x, -3, 3, 0.5}, {y, -3, 3, 0.5}), 1))
```

```
>> ListStreamPlot(Table({-j + 5, i - 5}, {j, 1, 9}, {i, 1, 9}))
```

### Related terms 
`StreamPlot`, `ListVectorPlot`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ListStreamPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ComposedPlots.java#L172)
