## InverseWaveletTransform

```
InverseWaveletTransform(dwd)
InverseWaveletTransform(dwd, wave)
InverseWaveletTransform(dwd, wave, wind)
```

> rebuilds the data from a `DiscreteWaveletData` object. With `wind` only these coefficients are used. An integer `r` below the refinement undoes the deepest `r` levels and gives a `DiscreteWaveletData` object.

See:
* [Wikipedia - Discrete wavelet transform](https://en.wikipedia.org/wiki/Discrete_wavelet_transform)

### Examples

```
>> InverseWaveletTransform(DiscreteWaveletTransform({7.,3.,5.,9.},HaarWavelet(),2),Automatic,{0,0})
{6.0,6.0,6.0,6.0}
```

### Related terms
[DiscreteWaveletTransform](DiscreteWaveletTransform.md), [DiscreteWaveletData](DiscreteWaveletData.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of InverseWaveletTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletTransforms.java#L1233)
