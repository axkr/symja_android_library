## DGaussianWavelet

```
DGaussianWavelet()
DGaussianWavelet(n)
```

> is the wavelet given by the `n`-th derivative of the Gauss function (default `2`), with the norm `1`.

See:
* [Wikipedia - Hermitian wavelet](https://en.wikipedia.org/wiki/Hermitian_wavelet)

### Examples

```
>> Chop(WaveletPsi(DGaussianWavelet(2),0.7)-WaveletPsi(MexicanHatWavelet(1),0.7))
0
```

### Related terms
`WaveletPsi`, [ContinuousWaveletTransform](ContinuousWaveletTransform.md), [MexicanHatWavelet](MexicanHatWavelet.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DGaussianWavelet](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletFunctions.java#L55)
