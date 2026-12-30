## ContinuousWaveletData

```
ContinuousWaveletData(...)[{oct, voc}]
ContinuousWaveletData(...)[spec, "Values"]
ContinuousWaveletData(...)["property"]
```

> is the result of `ContinuousWaveletTransform`. `spec` is a pair `{oct, voc}`, a list of pairs, a pattern or `All`. Properties are `"DataDimensions"`, `"DataMean"`, `"Octaves"`, `"Properties"`, `"SampleRate"`, `"Scales"`, `"Voices"`, `"Wavelet"`, `"WaveletIndex"` and `"WaveletScale"`. `Normal` gives the rules `{{oct,voc}->coefficients, ...}`.

See:
* [Wikipedia - Continuous wavelet transform](https://en.wikipedia.org/wiki/Continuous_wavelet_transform)

### Examples

```
>> ContinuousWaveletTransform({4,1,6,2,9,3,5,8},MorletWavelet(),{2,2})["WaveletIndex"]
{{1,1},{1,2},{2,1},{2,2}}
```

### Related terms
[ContinuousWaveletTransform](ContinuousWaveletTransform.md), [InverseContinuousWaveletTransform](InverseContinuousWaveletTransform.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ContinuousWaveletData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/ContinuousWavelets.java#L708)
