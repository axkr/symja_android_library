## StationaryWaveletTransform

```
StationaryWaveletTransform(data, wave, r)
```

> gives the stationary (undecimated) wavelet transform: all coefficient arrays have the size of the data, and the filters are dilated at each level. The data is extended periodically. A biorthogonal wavelet takes the data apart with its dual filters.

See:
* [Wikipedia - Stationary wavelet transform](https://en.wikipedia.org/wiki/Stationary_wavelet_transform)

### Examples

```
>> StationaryWaveletTransform({7,3,5,9},HaarWavelet(),1)[All]
{{0}->{8.0,5.0,4.0,7.0},{1}->{-1.0,-2.0,1.0,2.0}}
```

### Related terms
[DiscreteWaveletTransform](DiscreteWaveletTransform.md), [StationaryWaveletPacketTransform](StationaryWaveletPacketTransform.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StationaryWaveletTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletTransforms.java#L1171)
