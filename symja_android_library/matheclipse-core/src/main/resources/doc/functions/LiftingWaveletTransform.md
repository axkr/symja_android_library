## LiftingWaveletTransform

```
LiftingWaveletTransform(data, wave, r)
```

> gives the wavelet transform in the convention of the lifting scheme: the data is first extended to a multiple of `2^r` and the details have the opposite sign of `DiscreteWaveletTransform`.

See:
* [Wikipedia - Lifting scheme](https://en.wikipedia.org/wiki/Lifting_scheme)

### Examples

```
>> Normal(LiftingWaveletTransform({7,3,5,9},HaarWavelet(),1,WorkingPrecision->Infinity))
{{0}->{5*Sqrt(2),7*Sqrt(2)},{1}->{-2*Sqrt(2),2*Sqrt(2)}}
```

### Related terms
[DiscreteWaveletTransform](DiscreteWaveletTransform.md), [LiftingFilterData](LiftingFilterData.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LiftingWaveletTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletTransforms.java#L1195)
