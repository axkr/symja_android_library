## ListInterpolation

```
ListInterpolation({f1, f2, ...})
```

> gives an `InterpolatingFunction` whose value at `i` is `fi`.

```
ListInterpolation({f1, f2, ...}, {{xmin, xmax}})
```

> gives an `InterpolatingFunction` through the values placed evenly from `xmin` to `xmax`.

```
ListInterpolation(matrix)
```

> gives an `InterpolatingFunction` of two variables whose value at `{i, j}` is `matrix[[i, j]]`.

```
ListInterpolation(matrix, {{xmin, xmax}, {ymin, ymax}})
```

> gives an `InterpolatingFunction` of two variables through the values placed evenly over the two ranges.

The function is a polynomial between neighbouring points along each axis, through the values nearest to them, as `Interpolation` gives it for the points `{{x1, f1}, {x2, f2}, ...}`. Exact values at exact points give exact values of the function.

See
* [Wikipedia - Polynomial interpolation](https://en.wikipedia.org/wiki/Polynomial_interpolation)

### Options

* `InterpolationOrder -> 1` - interpolates linearly along each axis; the default is `3`

### Examples

```
>> f = ListInterpolation(Table(Sin(x)*Cos(y), {x, 0, 2, 0.25}, {y, 0, 2, 0.25}), {{0, 2}, {0, 2}});

>> Abs(f(1.1, 0.7) - Sin(1.1)*Cos(0.7)) < 10^-3
True

>> g = ListInterpolation({1, 4, 9, 16, 25, 36});

>> g(2.5)
6.25
```

### Related terms
[Interpolation](Interpolation.md), [NDSolve](NDSolve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ListInterpolation](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/ListInterpolation.java#L36)
