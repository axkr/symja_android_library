## DiscreteWaveletTransform

```
DiscreteWaveletTransform(data)
DiscreteWaveletTransform(data, wave)
DiscreteWaveletTransform(data, wave, r)
```

> gives the discrete wavelet transform of a vector or a matrix with `r` levels as a `DiscreteWaveletData` object. The default wavelet is `HaarWavelet()`. Options are `Padding` (`"Periodic"`, `"Reflected"`, `"Reversed"`, `"Fixed"` or a number) and `WorkingPrecision`; numeric data is transformed numerically and symbolic data with the machine numbers of the filters. With `WorkingPrecision->Infinity` exact and symbolic data is transformed exactly if the filters of the wavelet have a closed form. `r` can be at most `Floor(Log(2,n)+1/2)` for the shortest side `n` of the data, which has to be at least as long as the filter.

See:
* [Wikipedia - Discrete wavelet transform](https://en.wikipedia.org/wiki/Discrete_wavelet_transform)

### Examples

```
>> DiscreteWaveletTransform({7,3,5,9,2,6,4,4},HaarWavelet(),2)[{0,_}]
{{0,0}->{12.0,8.0},{0,1}->{-2.0,0.0}}
```

```
>> Normal(DiscreteWaveletTransform({7,3,5,9},HaarWavelet(),2,WorkingPrecision->Infinity))
{{0}->{5*Sqrt(2),7*Sqrt(2)},{1}->{2*Sqrt(2),-2*Sqrt(2)},{0,0}->{12},{0,1}->{-2}}
```

### Related terms
[DiscreteWaveletData](DiscreteWaveletData.md), [InverseWaveletTransform](InverseWaveletTransform.md), [WaveletThreshold](WaveletThreshold.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DiscreteWaveletTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletTransforms.java#L1163)
