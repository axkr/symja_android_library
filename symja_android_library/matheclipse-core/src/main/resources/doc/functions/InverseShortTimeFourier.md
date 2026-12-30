## InverseShortTimeFourier

```
InverseShortTimeFourier(stft)
```

> returns the signal with the short-time Fourier transform `stft`, a `ShortTimeFourierData` object or the matrix of the transforms of the partitions.

```
InverseShortTimeFourier(stft, n, d, window)
```

> for partitions of the length `n` with the offset `d`, weighted with `window`. By default these are the values in the `ShortTimeFourierData` object; for a matrix the offset is a third of `n` and there is no window.

The inverse transforms are multiplied by the window `w` and by `Total(w)/Total(w^2)`, and added where the partitions overlap. For an offset `d` smaller than `n` an element of the data therefore occurs several times in the sum; divide by the result for a signal of ones to get the data. The signal reaches to the end of the last partition, so that it may be longer than the transformed data.

See:
* [Wikipedia - Short-time Fourier transform](https://en.wikipedia.org/wiki/Short-time_Fourier_transform)

### Examples

```
>> InverseShortTimeFourier(ShortTimeFourier({2.0, 7.0, 1.0, 8.0}, 2, 2))
{2.0,7.0,1.0,8.0}

>> InverseShortTimeFourier(ShortTimeFourier({2.0, 7.0, 1.0, 8.0}, 2, 1))
{2.0,14.0,2.0,16.0,8.0}
```

### Related terms
[Fourier](Fourier.md), [InverseFourier](InverseFourier.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of InverseShortTimeFourier](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/SpectralFunctions.java#L404)
