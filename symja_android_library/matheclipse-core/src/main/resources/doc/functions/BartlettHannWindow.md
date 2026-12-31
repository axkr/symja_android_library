## BartlettHannWindow

```
BartlettHannWindow(x)
```

> is the Bartlett-Hann window on `-1/2 <= x <= 1/2`, and `0` outside.

It is `31/50 - 12/25*Abs(x) + 19/50*Cos(2*Pi*x)`. `FunctionExpand` gives the formulas of the two sides.

See
* [Wikipedia - Window function](https://en.wikipedia.org/wiki/Window_function)

### Examples

```
>> BartlettHannWindow(1/3)
27/100
```

### Related terms

`BartlettWindow`, `HannWindow`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BartlettHannWindow](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/WindowFunctions.java#L180)
