## WaveletMapIndexed

```
WaveletMapIndexed(f, dwd)
WaveletMapIndexed(f, dwd, wind)
```

> replaces the coefficients `c` at the wavelet index `w` by `f(c, w)`, which must be an array of the same dimensions as `c`.

See:
* [Wikipedia - Discrete wavelet transform](https://en.wikipedia.org/wiki/Discrete_wavelet_transform)

### Examples

```
>> WaveletMapIndexed(2*#1&,DiscreteWaveletTransform({7,3,5,9},HaarWavelet(),1),{1})[All]
{{0}->{7.07107,9.89949},{1}->{5.65685,-5.65685}}
```

### Related terms
[WaveletThreshold](WaveletThreshold.md), [DiscreteWaveletData](DiscreteWaveletData.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of WaveletMapIndexed](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletTransforms.java#L1661)
