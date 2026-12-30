## WaveletThreshold

```
WaveletThreshold(dwd)
WaveletThreshold(dwd, specification)
WaveletThreshold(dwd, specification, wind)
```

> changes the coefficients which are small compared to a threshold, by default the detail coefficients of the basis with `"Universal"` hard thresholding. A specification is `{method, delta}` with the methods `"Hard"`, `"Soft"`, `"Firm"`, `"PiecewiseGarrote"`, `"SmoothGarrote"`, `"Hyperbola"` or `{"LargestCoefficients", k}`; `delta` is a number, `"Universal"`, `"UniversalLevel"` or `"SURE"`.

See:
* [Wikipedia - Thresholding](https://en.wikipedia.org/wiki/Wavelet#Applications)

### Examples

```
>> WaveletThreshold(DiscreteWaveletTransform({7.,3.,5.,9.,2.,8.},HaarWavelet(),1),{"Hard",3.})[{1},"Values"]
{{0.0,0.0,-4.24264}}
```

### Related terms
[DiscreteWaveletTransform](DiscreteWaveletTransform.md), [WaveletMapIndexed](WaveletMapIndexed.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of WaveletThreshold](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletTransforms.java#L1486)
