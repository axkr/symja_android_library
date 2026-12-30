## DiscreteWaveletPacketTransform

```
DiscreteWaveletPacketTransform(data, wave, r)
```

> gives the wavelet packet transform, which splits the high pass coefficients too. The default number of levels is at most `4`.

See:
* [Wikipedia - Wavelet packet decomposition](https://en.wikipedia.org/wiki/Wavelet_packet_decomposition)

### Examples

```
>> DiscreteWaveletPacketTransform({7,3,5,9},HaarWavelet(),2)["WaveletIndex"]
{{0},{1},{0,0},{0,1},{1,0},{1,1}}
```

### Related terms
[WaveletBestBasis](WaveletBestBasis.md), [StationaryWaveletPacketTransform](StationaryWaveletPacketTransform.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DiscreteWaveletPacketTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletTransforms.java#L1179)
