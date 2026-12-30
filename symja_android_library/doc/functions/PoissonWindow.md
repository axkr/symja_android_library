## PoissonWindow

```
PoissonWindow(x, a)
```

> is the Poisson window `E^(-2*a*Abs(x))` on `-1/2 <= x <= 1/2`, and `0` outside.

The parameter `a` is `3` by default. `FunctionExpand` gives the formulas of the two sides.

See
* [Wikipedia - Window function](https://en.wikipedia.org/wiki/Window_function)

### Examples

```
>> PoissonWindow(1/4)
1/E^(3/2)

>> PoissonWindow(-1/8, 2)
1/Sqrt(E)
```

### Related terms

`CauchyWindow`, `GaussianWindow`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PoissonWindow](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/WindowFunctions.java#L180)
