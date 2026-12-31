## MandelbrotSetIterationCount

```
MandelbrotSetIterationCount(c)
```

> gives the number of iterates of `z -> z^2 + c`, starting at `0`, with `Abs(z) <= 2`, up to `MaxIterations` (1000).

```
MandelbrotSetIterationCount(c, n)
```

> iterates at most `n` times.

A point in the main cardioid or the period 2 bulb, which never escapes, gives `MaxIterations + 1`.

### Examples

```
>> MandelbrotSetIterationCount(1)
2

>> MandelbrotSetIterationCount(-0.1, 50)
51
```

### Related terms 
[MandelbrotSetMemberQ](MandelbrotSetMemberQ.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MandelbrotSetIterationCount](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FractalNumberFunctions.java#L272)
