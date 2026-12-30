## LiftingFilterData

```
LiftingFilterData(wave)["filter"]
```

> stands for the lifting filters of a wavelet with compact support. It is given by `WaveletFilterCoefficients(wave, "LiftingFilter")` and can be used as the wavelet of a transform.

See:
* [Wikipedia - Lifting scheme](https://en.wikipedia.org/wiki/Lifting_scheme)

### Examples

```
>> WaveletFilterCoefficients(HaarWavelet(),"LiftingFilter")["PrimalLowpass"]
{{0,0.5},{1,0.5}}
```

### Related terms
[LiftingWaveletTransform](LiftingWaveletTransform.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LiftingFilterData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletTransforms.java#L1421)
