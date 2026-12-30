## InverseContinuousWaveletTransform

```
InverseContinuousWaveletTransform(cwd)
InverseContinuousWaveletTransform(cwd, wave)
InverseContinuousWaveletTransform(cwd, wave, spec)
```

> rebuilds data from continuous wavelet coefficients: the real data with the mean of the original data whose transform is closest to the coefficients in the sense of least squares.

See:
* [Wikipedia - Continuous wavelet transform](https://en.wikipedia.org/wiki/Continuous_wavelet_transform)

### Related terms
[ContinuousWaveletTransform](ContinuousWaveletTransform.md), [ContinuousWaveletData](ContinuousWaveletData.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of InverseContinuousWaveletTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/ContinuousWavelets.java#L626)
