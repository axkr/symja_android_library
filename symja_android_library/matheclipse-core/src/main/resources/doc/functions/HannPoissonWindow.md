## HannPoissonWindow

```
HannPoissonWindow(x)
```

> the window function `(1+Cos(2*Pi*x))/2*E^(-2*Abs(x))` for `-1/2 <= x <= 1/2` and `0` elsewhere.

```
HannPoissonWindow(x, a)
```

> uses the factor `E^(-2*a*Abs(x))`.

See
* [Wikipedia - Window function](https://en.wikipedia.org/wiki/Window_function)

### Examples

```
>> HannPoissonWindow({0, 1/4, -1/3, 1/2, 3})
{1,1/(2*Sqrt(E)),1/(4*E^(2/3)),0,0}
```

```
>> HannPoissonWindow(1/4, 3)
1/(2*E^(3/2))
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of HannPoissonWindow](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/WindowFunctions.java#L180)
