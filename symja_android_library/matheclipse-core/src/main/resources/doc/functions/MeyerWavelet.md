## MeyerWavelet

```
MeyerWavelet()
MeyerWavelet(n)
MeyerWavelet(n, lim)
```

> is the Meyer wavelet with an auxiliary polynomial of order `n` (default `3`) and the filter truncated to the indices `-lim` to `lim` (default `8`). The truncated filter rebuilds the data only approximately.

See:
* [Wikipedia - Meyer wavelet](https://en.wikipedia.org/wiki/Meyer_wavelet)

### Examples

```
>> WaveletFilterCoefficients(MeyerWavelet(2,2))
{{-2,-0.0278821},{-1,0.312786},{0,0.529475},{1,0.312786},{2,-0.0278821}}
```

### Related terms
`WaveletFilterCoefficients`, [ShannonWavelet](ShannonWavelet.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MeyerWavelet](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletFunctions.java#L55)
