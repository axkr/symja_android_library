## MandelbrotSetMemberQ

```
MandelbrotSetMemberQ(c)
```

> gives `True` if `c` is in the Mandelbrot set: in the main cardioid or the period 2 bulb, or with an orbit which hasn't escaped after `MaxIterations` steps. In the last case the message `MandelbrotSetMemberQ::maxiter` says that the point may only be very close to the set.

### Examples

```
>> MandelbrotSetMemberQ({0, I, 2})
{True,True,False}
```

### Related terms 
[MandelbrotSetIterationCount](MandelbrotSetIterationCount.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MandelbrotSetMemberQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FractalNumberFunctions.java#L272)
