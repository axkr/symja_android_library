## CoifletWavelet

```
CoifletWavelet()
CoifletWavelet(n)
```

> is the Coiflet wavelet of order `n` from `1` to `5` (default `2`), an orthogonal wavelet whose scaling function has vanishing moments too.

See:
* [Wikipedia - Coiflet](https://en.wikipedia.org/wiki/Coiflet)

### Examples

```
>> Length(WaveletFilterCoefficients(CoifletWavelet(3)))
18
```

### Related terms
`WaveletFilterCoefficients`, `WaveletPhi`, `WaveletPsi`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CoifletWavelet](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/WaveletFunctions.java#L55)
