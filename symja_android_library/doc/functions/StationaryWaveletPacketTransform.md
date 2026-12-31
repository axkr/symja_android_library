## StationaryWaveletPacketTransform

```
StationaryWaveletPacketTransform(data, wave, r)
```

> gives the full tree of the stationary wavelet transform.

See:
* [Wikipedia - Wavelet packet decomposition](https://en.wikipedia.org/wiki/Wavelet_packet_decomposition)

### Examples

```
>> StationaryWaveletPacketTransform({7,3,5,9},HaarWavelet(),2)["BasisIndex"]
{{0,0},{0,1},{1,0},{1,1}}
```

### Related terms
[StationaryWaveletTransform](StationaryWaveletTransform.md), [WaveletBestBasis](WaveletBestBasis.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StationaryWaveletPacketTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletTransforms.java#L1187)
