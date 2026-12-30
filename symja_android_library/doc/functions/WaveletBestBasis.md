## WaveletBestBasis

```
WaveletBestBasis(dwd)
WaveletBestBasis(dwd, cost)
```

> chooses the basis of a wavelet packet transform with the smallest total cost. The cost is `"ShannonEntropy"` (default), `"LogEnergy"`, `{"Norm", p}`, `{"Threshold", delta}` or a function of the coefficients.

See:
* [Wikipedia - Wavelet packet decomposition](https://en.wikipedia.org/wiki/Wavelet_packet_decomposition)

### Examples

```
>> WaveletBestBasis(DiscreteWaveletPacketTransform(Table(3.,{8})))["BasisIndex"]
{{1},{0,1},{0,0,0},{0,0,1}}
```

### Related terms
[DiscreteWaveletPacketTransform](DiscreteWaveletPacketTransform.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of WaveletBestBasis](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletTransforms.java#L1733)
