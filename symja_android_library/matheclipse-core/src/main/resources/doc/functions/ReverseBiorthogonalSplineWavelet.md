## ReverseBiorthogonalSplineWavelet

```
ReverseBiorthogonalSplineWavelet()
ReverseBiorthogonalSplineWavelet(n, m)
```

> is the biorthogonal spline wavelet of the orders `(n, m)` (default `(4, 2)`) with the primal and the dual filters swapped.

See:
* [Wikipedia - Wavelet](https://en.wikipedia.org/wiki/Wavelet)

### Examples

```
>> WaveletFilterCoefficients(ReverseBiorthogonalSplineWavelet(1,3),"PrimalLowpass",WorkingPrecision->Infinity)
{{0,1/2},{1,1/2}}
```

### Related terms
`WaveletFilterCoefficients`, [CDFWavelet](CDFWavelet.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ReverseBiorthogonalSplineWavelet](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletFunctions.java#L55)
