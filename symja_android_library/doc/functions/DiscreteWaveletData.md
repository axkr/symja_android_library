## DiscreteWaveletData

```
DiscreteWaveletData(...)[wind]
DiscreteWaveletData(...)[wind, form]
DiscreteWaveletData(...)["property"]
```

> is the result of the discrete wavelet transforms. A wavelet index `wind` is the path from the data to a node of the transform tree: `0` is the low pass and `1` the high pass child. `wind` can also be a list of indices, a pattern, `All` or `Automatic` (the basis). The forms are `"Rules"`, `"Values"` and `"Inverse"`. Properties are `"BasisIndex"`, `"DataDimensions"`, `"Dimensions"`, `"EnergyFraction"`, `"Padding"`, `"Properties"`, `"Refinement"`, `"ThresholdValues"`, `"Transform"`, `"Wavelet"` and `"WaveletIndex"`. `Normal` gives the rules `{wind->coefficients, ...}`.

See:
* [Wikipedia - Discrete wavelet transform](https://en.wikipedia.org/wiki/Discrete_wavelet_transform)

### Examples

```
>> DiscreteWaveletTransform({7,3,5,9,2,6,4,4},HaarWavelet(),2)["BasisIndex"]
{{1},{0,1},{0,0}}
```

### Related terms
[DiscreteWaveletTransform](DiscreteWaveletTransform.md), [InverseWaveletTransform](InverseWaveletTransform.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DiscreteWaveletData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletTransforms.java#L1316)
