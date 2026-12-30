## CepstrumArray

```
CepstrumArray(data)
```

> gives the power cepstrum of `data`: the squared absolute values of the inverse Fourier transform of the logarithm of the power spectrum.

```
CepstrumArray(data, "Real")
```

> gives the real cepstrum, from the logarithm of the absolute values of the spectrum.

The data may be a vector or an array. `$MachineEpsilon` is added to the spectrum before the logarithm, so that zeros are allowed. Exact data give machine numbers; the digits of data with a higher precision are kept.

See
* [Wikipedia - Cepstrum](https://en.wikipedia.org/wiki/Cepstrum)

### Examples

```
>> CepstrumArray({1, 2, 3, 4, 7}, "Real")
```

### Related terms

[Fourier](Fourier.md), [InverseFourier](InverseFourier.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of CepstrumArray](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/SpectralFunctions.java#L711)
