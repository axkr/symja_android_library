## ContinuousWaveletTransform

```
ContinuousWaveletTransform(data)
ContinuousWaveletTransform(data, wave)
ContinuousWaveletTransform(data, wave, {octaves, voices})
```

> is a continuous wavelet transform giving a `ContinuousWaveletData` object. It compares the real numbers in `data` with shifted and stretched copies of a wavelet. The default wavelet is `MexicanHatWavelet(1)` with `Floor(Log(2,n/2))` octaves of 4 voices. The scales are `a*2^(oct-1+voc/voices)`, where `1/a` is the Fourier period of the wavelet, and the coefficients are computed periodically in the Fourier domain.

See:
* [Wikipedia - Continuous wavelet transform](https://en.wikipedia.org/wiki/Continuous_wavelet_transform)

### Examples

```
>> c=ContinuousWaveletTransform(N(Range(32)));{c["Octaves"],c["Voices"],c["Wavelet"]}
{4,4,MexicanHatWavelet(1)}
```

### Related terms
[ContinuousWaveletData](ContinuousWaveletData.md), [InverseContinuousWaveletTransform](InverseContinuousWaveletTransform.md), [WaveletScalogram](WaveletScalogram.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ContinuousWaveletTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/ContinuousWavelets.java#L490)
