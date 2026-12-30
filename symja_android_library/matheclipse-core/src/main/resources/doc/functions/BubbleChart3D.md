## BubbleChart3D

```
BubbleChart3D({{x1, y1, z1, s1}, {x2, y2, z2, s2}, ...})
```

> draws a sphere at every point `{x, y, z}`, whose volume stands for the size `s`.

```
BubbleChart3D({data1, data2, ...})
```

> draws several datasets, each in its own color.

The largest sphere has a fifth of the smallest extent of the points as its radius; the radius of the others shrinks with the cube root of the size.

See
* [Wikipedia - Bubble chart](https://en.wikipedia.org/wiki/Bubble_chart)

### Examples

```
>> BubbleChart3D({{1, 1, 1, 5}, {2, 3, 1, 10}, {3, 2, 4, 20}})

>> Length(Cases(BubbleChart3D({{1, 1, 1, 5}, {2, 3, 1, 10}, {3, 2, 4, 20}}), _Sphere, Infinity))
3
```

### Related terms
[BubbleChart](BubbleChart.md), [BubbleSizes](BubbleSizes.md), [ListPointPlot3D](ListPointPlot3D.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of BubbleChart3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/BubbleChart3D.java#L25)
