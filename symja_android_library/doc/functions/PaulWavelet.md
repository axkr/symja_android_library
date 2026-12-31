## PaulWavelet

```
PaulWavelet()
PaulWavelet(n)
```

> is the complex Paul wavelet of order `n` (default `4`).

See:
* [Wikipedia - Continuous wavelet transform](https://en.wikipedia.org/wiki/Continuous_wavelet_transform)

### Examples

```
>> WaveletPsi(PaulWavelet(1),t)
(I*Sqrt(2/Pi))/(1-I*t)^2
```

### Related terms
`WaveletPsi`, [ContinuousWaveletTransform](ContinuousWaveletTransform.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PaulWavelet](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletFunctions.java#L55)
