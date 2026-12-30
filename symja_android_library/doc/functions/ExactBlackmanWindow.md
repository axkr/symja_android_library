## ExactBlackmanWindow

```
ExactBlackmanWindow(x)
```

> is the Blackman window with the coefficients `7938`, `9240` and `1430` of `18608` on `-1/2 <= x <= 1/2`, and `0` outside.

It is `(7938 + 9240*Cos(2*Pi*x) + 1430*Cos(4*Pi*x))/18608`. `FunctionExpand` gives the `Piecewise` form.

See
* [Wikipedia - Window function](https://en.wikipedia.org/wiki/Window_function)

### Examples

```
>> ExactBlackmanWindow(1/4)
1627/4652
```

### Related terms

`BlackmanWindow`, `HammingWindow`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ExactBlackmanWindow](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/WindowFunctions.java#L180)
