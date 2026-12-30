## BohmanWindow

```
BohmanWindow(x)
```

> is the Bohman window on `-1/2 <= x <= 1/2`, and `0` outside.

It is `(1-2*Abs(x))*Cos(2*Pi*Abs(x)) + Sin(2*Pi*Abs(x))/Pi`. `FunctionExpand` gives the formulas of the two sides.

See
* [Wikipedia - Window function](https://en.wikipedia.org/wiki/Window_function)

### Examples

```
>> BohmanWindow(1/4)
1/Pi
```

### Related terms

`ParzenWindow`, `CosineWindow`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BohmanWindow](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/WindowFunctions.java#L180)
