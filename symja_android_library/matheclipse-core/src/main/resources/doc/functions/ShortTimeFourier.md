## ShortTimeFourier

```
ShortTimeFourier(data)
ShortTimeFourier(data, n)
ShortTimeFourier(data, n, d)
ShortTimeFourier(data, n, d, window)
```

> gives the Fourier transforms of the partitions of length `n` which start at the multiples of the offset `d` as a `ShortTimeFourierData` object. By default `n` is the power of two from the square root of the length of the data and `d` is `Quotient(n,3)`. A partition beyond the end of the data repeats its last element. The default `FourierParameters` are `{1,-1}`.

See:
* [Wikipedia - Short-time Fourier transform](https://en.wikipedia.org/wiki/Short-time_Fourier_transform)

### Examples

```
>> Length(ShortTimeFourier(N(Range(8)))["Data"])
8
```

### Related terms
[ShortTimeFourierData](ShortTimeFourierData.md), [Spectrogram](Spectrogram.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ShortTimeFourier](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/SpectralFunctions.java#L316)
