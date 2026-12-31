## GradientOrientationFilter

```
GradientOrientationFilter(data, r)
```

> gives the angle of the line along the gradient of a matrix or an image at every position, smoothed with a Gaussian of the radius `r` and the standard deviation `r/2`. The angles lie between `-Pi/2` and `Pi/2`.

```
GradientOrientationFilter(data, {r, sigma})
```

> uses the standard deviation `sigma`.

The angle is counted counterclockwise from the direction of the rows, with the first row at the top. A position without a gradient has the angle `0`.

### Examples

```
>> GradientOrientationFilter({{0, 0}, {1, 1}}, 1)
{{1.5708,1.5708},
 {1.5708,1.5708}}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GradientOrientationFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageFilterFunctions.java#L1102)
