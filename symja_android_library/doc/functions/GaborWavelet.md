## GaborWavelet

```
GaborWavelet()
GaborWavelet(omega)
```

> is the complex Gabor wavelet of frequency `omega` (default `6`).

See:
* [Wikipedia - Gabor wavelet](https://en.wikipedia.org/wiki/Gabor_wavelet)

### Examples

```
>> WaveletPsi(GaborWavelet(5),t)
E^(I*5*t-t^2/2)/Pi^(1/4)
```

### Related terms
`WaveletPsi`, [ContinuousWaveletTransform](ContinuousWaveletTransform.md), [MorletWavelet](MorletWavelet.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GaborWavelet](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletFunctions.java#L55)
