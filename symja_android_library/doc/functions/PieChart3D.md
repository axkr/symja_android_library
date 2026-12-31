## PieChart3D

```
PieChart3D({v1, v2, ...})
```

> draws a three dimensional pie: slices with angles in proportion to the values, clockwise from the left, of radius 1 and height 1 in a box flattened to `BoxRatios -> {1, 1, 0.1}`.

```
PieChart3D({data1, data2, ...})
```

> draws the first dataset as a pie and each further one as a ring 0.5 apart around it; every ring takes the colours from the first one on.

It is drawn by `SectorChart3D` and takes its options, `ChartElementFunction -> "ProfileSector3D"` or `"TorusSector3D"` among them.

### Examples

```
>> PieChart3D({3, 5, 2, 4})
```

### Related terms 
[PieChart](PieChart.md), `SectorChart3D`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PieChart3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ChartExtras.java#L275)
