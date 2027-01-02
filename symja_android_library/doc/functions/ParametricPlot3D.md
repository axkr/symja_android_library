## ParametricPlot3D

```
ParametricPlot3D({fx, fy, fz}, {u, umin, umax})
```

> draws the curve through the points `{fx, fy, fz}` for the parameter `u`.

```
ParametricPlot3D({fx, fy, fz}, {u, umin, umax}, {v, vmin, vmax})
```

> draws the surface with the two parameters `u` and `v`.

```
ParametricPlot3D({fx, fy, fz}, Element({u, v}, region))
```

> draws the surface for the parameters in the two-dimensional `region`. It is blue and has no mesh lines, unless `PlotStyle` or `Mesh` ask for something else.

A list of points draws several curves or surfaces. The options `Mesh`, `Exclusions`, `ClippingStyle` and `MaxRecursion` work as in [Plot3D](Plot3D.md). `RegionFunction` restricts the surface to the points for which a function of `x`, `y`, `z`, `u` and `v` is `True`, in addition to a region.

See
* [Wikipedia - Parametric surface](https://en.wikipedia.org/wiki/Parametric_surface)

### Examples

```
>> ParametricPlot3D({Cos(u), Sin(u), u/5}, {u, 0, 6*Pi})

>> ParametricPlot3D({(3+Cos(v))*Cos(u), (3+Cos(v))*Sin(u), Sin(v)}, Element({u, v}, Rectangle({0, 0}, {3*Pi/2, 2*Pi})))

>> ParametricPlot3D({(3+v)*Cos(u), (3+v)*Sin(u), u}, Element({u, v}, Disk({0, 0}, {3, 1})))
```

### Related terms
[ParametricPlot](ParametricPlot.md), [Plot3D](Plot3D.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ParametricPlot3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/ParametricPlot3D.java#L28) 
