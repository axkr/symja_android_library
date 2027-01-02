## DiscretePlot3D

```
DiscretePlot3D(f, {x, xmin, xmax}, {y, ymin, ymax})
```

> plots the values of `f` at the integers `x` from `xmin` to `xmax` and `y` from `ymin` to `ymax` as points on stems.

```
DiscretePlot3D(f, {x, xmin, xmax, dx}, {y, ymin, ymax, dy})
```

> uses the steps `dx` and `dy`. The bounds and the steps can be exact numbers like `2*Pi`.

```
DiscretePlot3D({f1, f2, ...}, {x, xmin, xmax}, {y, ymin, ymax})
```

> plots several functions.

**Note**: This feature is available in the console app and in the web interface.

### Examples

```
>> DiscretePlot3D(x*y, {x, -3, 3}, {y, -3, 3})
```

`ExtentSize->Full` draws translucent bars which touch each other:

```
>> DiscretePlot3D({Cos(x-y), x*y/20}, {x, 0, Pi, Pi/8}, {y, 0, Pi, Pi/8}, ExtentSize->Full)
```

### Related terms
[DiscretePlot](DiscretePlot.md), [Plot3D](Plot3D.md)






### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of DiscretePlot3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/DiscretePlot3D.java#L27) 
