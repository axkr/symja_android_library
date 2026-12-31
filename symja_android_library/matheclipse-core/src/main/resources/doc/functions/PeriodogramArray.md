## PeriodogramArray

```
PeriodogramArray(data)
PeriodogramArray(data, n)
PeriodogramArray(data, n, d)
PeriodogramArray(data, n, d, window)
PeriodogramArray(data, n, d, window, m)
```

> gives the squared magnitudes of the discrete Fourier transform, averaged over the partitions of length `n` and offset `d`. `window` is a list of `n` weights or a window function. `m` is the length to which the partitions are padded. A matrix gives its two dimensional periodogram. The option `FourierParameters` is supported.

See:
* [Wikipedia - Periodogram](https://en.wikipedia.org/wiki/Periodogram)

### Examples

```
>> PeriodogramArray({2,5,1,4})
{36.0,0.5,9.0,0.5}
```

### Related terms
[Periodogram](Periodogram.md), [Fourier](Fourier.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PeriodogramArray](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/PeriodogramArray.java#L28)
