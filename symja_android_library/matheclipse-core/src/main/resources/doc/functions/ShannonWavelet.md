## ShannonWavelet

```
ShannonWavelet()
ShannonWavelet(lim)
```

> is the Shannon wavelet with the filter truncated to the indices `-lim` to `lim` (default `10`). The truncated filter rebuilds the data only approximately.

See:
* [Wikipedia - Shannon wavelet](https://en.wikipedia.org/wiki/Shannon_wavelet)

### Examples

```
>> WaveletPhi(ShannonWavelet(),x)
Sinc(Pi*x)
```

### Related terms
`WaveletPhi`, `WaveletPsi`, [MeyerWavelet](MeyerWavelet.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ShannonWavelet](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletFunctions.java#L55)
