## CDFWavelet

```
CDFWavelet()
CDFWavelet("5/3")
```

> is the Cohen-Daubechies-Feauveau wavelet `"9/7"` (default) or `"5/3"`.

See:
* [Wikipedia - Cohen-Daubechies-Feauveau wavelet](https://en.wikipedia.org/wiki/Cohen%E2%80%93Daubechies%E2%80%93Feauveau_wavelet)

### Examples

```
>> WaveletFilterCoefficients(CDFWavelet("5/3"))
{{-1,0.25},{0,0.5},{1,0.25}}
```

### Related terms
`WaveletFilterCoefficients`, [ReverseBiorthogonalSplineWavelet](ReverseBiorthogonalSplineWavelet.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CDFWavelet](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletFunctions.java#L55)
