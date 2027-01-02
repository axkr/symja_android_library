## SingularValuePlot

```
SingularValuePlot(sys)
```

> plots the singular values of the transfer matrix of a linear model at `I*w` over the frequency `w`, or at `E^(I*w*T)` for a discrete-time model with the sampling period `T`.

```
SingularValuePlot(sys, {wmin, wmax})
```

> plots them for the frequencies from `wmin` to `wmax`.

```
SingularValuePlot(expr, {w, wmin, wmax})
```

> plots the singular values of the matrix `expr`, which depends on `w`.

The frequency has a logarithmic scale and the values are given in decibels. The option `ScalingFunctions->{"Linear", "Absolute"}` changes both.

See
* [Wikipedia - Singular value](https://en.wikipedia.org/wiki/Singular_value)

### Examples

```
>> SingularValuePlot(TransferFunctionModel({{1/s,1/(s+1)},{2,1/s}},s))
```

### Related terms


### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SingularValuePlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TransferFunctionForms.java#L271)
