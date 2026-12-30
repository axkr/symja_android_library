## MexicanHatWavelet

```
MexicanHatWavelet()
MexicanHatWavelet(sigma)
```

> is the Mexican hat (Ricker) wavelet of width `sigma` (default `1`).

See:
* [Wikipedia - Ricker wavelet](https://en.wikipedia.org/wiki/Ricker_wavelet)

### Examples

```
>> WaveletPsi(MexicanHatWavelet(2),t)
(Sqrt(2/3)*(1-t^2/4))/(E^(t^2/8)*Pi^(1/4))
```

### Related terms
`WaveletPsi`, [ContinuousWaveletTransform](ContinuousWaveletTransform.md), [DGaussianWavelet](DGaussianWavelet.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MexicanHatWavelet](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletFunctions.java#L55)
