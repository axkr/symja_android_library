## LaplacianGaussianFilter

```
LaplacianGaussianFilter(data, r)
```

> gives the Laplacian of a vector, a matrix or an image smoothed with a Gaussian of the radius `r` and the standard deviation `r/2`.

```
LaplacianGaussianFilter(data, {r, sigma})
```

> uses the standard deviation `sigma`.

The values beyond the border are those of the border.

### Examples

```
>> LaplacianGaussianFilter({0, 1, 4, 9, 16, 25, 36}, 1)
{1.0,2.0,2.0,2.0,2.0,2.0,-11.0}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LaplacianGaussianFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageFilterFunctions.java#L1081)
