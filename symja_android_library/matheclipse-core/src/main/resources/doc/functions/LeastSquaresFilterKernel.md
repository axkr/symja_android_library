## LeastSquaresFilterKernel

```
LeastSquaresFilterKernel({"type", spec}, n)
```

> gives the `n` values of the impulse response whose frequency response has the least mean squared error. The frequencies are between `0` and `Pi`.

```
LeastSquaresFilterKernel({{{w1, w2}, {w3, w4}, ...}, {a1, a2, ...}, {c1, c2, ...}}, n)
```

> takes the error only in the bands `{w1, w2}, {w3, w4}, ...` with the amplitudes `a1, a2, ...` and the optional weights `c1, c2, ...`.

The types are `"Lowpass"`, `"Highpass"`, `"Differentiator"` and `"Hilbert"` with a cutoff frequency, `"Bandpass"` and `"Bandstop"` with `{w1, w2}` or with the center frequency and quality factor `{{w, q}}`, and `"Multiband"` with `{w1, ...}, {a1, a2, ...}`.

The option `WorkingPrecision -> Infinity` gives exact values.

See
* [Wikipedia - Finite impulse response](https://en.wikipedia.org/wiki/Finite_impulse_response)

### Examples

```
>> LeastSquaresFilterKernel({"Lowpass", Pi/3}, 5, WorkingPrecision -> Infinity)
{Sqrt(3)/(4*Pi),Sqrt(3)/(2*Pi),1/3,Sqrt(3)/(2*Pi),Sqrt(3)/(4*Pi)}
```

```
>> LeastSquaresFilterKernel({"Differentiator", Pi}, 3)
{1.0,0.0,-1.0}
```

### Related terms

[EquirippleFilterKernel](EquirippleFilterKernel.md), [FrequencySamplingFilterKernel](FrequencySamplingFilterKernel.md), [ListConvolve](ListConvolve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LeastSquaresFilterKernel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FilterKernels.java#L273)
