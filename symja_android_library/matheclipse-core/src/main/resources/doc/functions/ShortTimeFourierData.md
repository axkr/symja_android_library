## ShortTimeFourierData

```
ShortTimeFourierData(...)["property"]
```

> is the result of `ShortTimeFourier`. Properties are `"Data"`, `"PartitionSize"`, `"PartitionOffset"`, `"SmoothingWindow"`, `"PartitionPadding"`, `"FourierParameters"`, `"SampleRate"` and `"DataType"`.

See:
* [Wikipedia - Short-time Fourier transform](https://en.wikipedia.org/wiki/Short-time_Fourier_transform)

### Examples

```
>> ShortTimeFourier(N(Range(8)))["PartitionOffset"]
1
```

### Related terms
[ShortTimeFourier](ShortTimeFourier.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ShortTimeFourierData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/SpectralFunctions.java#L351)
