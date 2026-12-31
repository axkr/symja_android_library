## ComplexRegionPlot

```
ComplexRegionPlot(pred, {z, zmin, zmax})
```

> shows where the predicate `pred` of the complex variable `z` is true, in the rectangle with the corners `zmin` and `zmax`.

```
ComplexRegionPlot(pred, {z, r})
```

> plots the square from `-r - r*I` to `r + r*I`.

It is the `RegionPlot` of `pred` with `z = x + I*y`, and takes its options. A list of predicates draws one region each.

### Examples

```
>> ComplexRegionPlot(Abs(z) <= 1, {z, -1.5 - 1.5*I, 1.5 + 1.5*I})
```

```
>> ComplexRegionPlot({Re(z^2) < 1, Im(z^2) < 1}, {z, 2})
```

### Related terms 
`RegionPlot`, `ComplexPlot`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ComplexRegionPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ComposedPlots.java#L319)
