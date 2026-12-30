## FrequencySamplingFilterKernel

```
FrequencySamplingFilterKernel({a1, ..., ak}, m)
```

> gives the impulse response of the type `m` whose frequency response has the amplitudes `a1, ..., ak` at multiples of `2*Pi/n`.

```
FrequencySamplingFilterKernel({{w1, ..., wk}, {a1, ..., ak}}, n, window)
```

> gives the impulse response of the length `n` for the linearly interpolated amplitudes, multiplied by the window function. This form gives machine numbers only; it stays unevaluated for another `WorkingPrecision`.

The types are `1` (default), symmetric with the length `n = 2*k-1`, `2`, symmetric with `n = 2*k`, `3`, antisymmetric with `n = 2*k+1`, and `4`, antisymmetric with `n = 2*k`. The multiples begin with `0` for a symmetric kernel and with `1` for an antisymmetric one, whose response at the frequency `0` always vanishes. With the option `"Shifted" -> True` the frequencies are the odd multiples of `Pi/n`.

See
* [Wikipedia - Finite impulse response](https://en.wikipedia.org/wiki/Finite_impulse_response)

### Examples

```
>> Total(FrequencySamplingFilterKernel({1, 0, 0}, WorkingPrecision -> Infinity))
1
```

```
>> FrequencySamplingFilterKernel({1, 1, 0, 0})
```

### Related terms

[LeastSquaresFilterKernel](LeastSquaresFilterKernel.md), [EquirippleFilterKernel](EquirippleFilterKernel.md), [ListConvolve](ListConvolve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FrequencySamplingFilterKernel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FilterKernels.java#L787)
