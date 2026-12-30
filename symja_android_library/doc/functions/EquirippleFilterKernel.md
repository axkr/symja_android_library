## EquirippleFilterKernel

```
EquirippleFilterKernel({{{w1, w2}, {w3, w4}, ...}, {a1, a2, ...}}, n)
```

> gives the `n` values of the impulse response whose frequency response has the least maximal error in the bands `{w1, w2}, {w3, w4}, ...` with the amplitudes `a1, a2, ...`. A third list gives the weights of the errors.

```
EquirippleFilterKernel({"type", bands, amplitudes}, n)
```

> gives a filter of the type `"Multiband"`, `"Differentiator"` or `"Hilbert"`. The response of a differentiator is the amplitude times `w/(2*Pi)`, and its relative errors are minimized. Weights can be a fourth element.

The option `"GridDensity"` is the number of frequencies which are examined for each coefficient, `16` by default.

See
* [Wikipedia - Parks-McClellan filter design algorithm](https://en.wikipedia.org/wiki/Parks%E2%80%93McClellan_filter_design_algorithm)

### Examples

```
>> EquirippleFilterKernel({{{0, 1}, {1.5, Pi}}, {1, 0}}, 11)
```

### Related terms

[LeastSquaresFilterKernel](LeastSquaresFilterKernel.md), [FrequencySamplingFilterKernel](FrequencySamplingFilterKernel.md), [ListConvolve](ListConvolve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of EquirippleFilterKernel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FilterKernels.java#L470)
