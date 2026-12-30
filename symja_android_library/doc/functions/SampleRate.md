## SampleRate

```
SampleRate -> r
```

> is an option of functions for sampled signals such as `Audio` or `Periodogram`: the number of samples per second.

`SampleRate` has no evaluation of its own.

See
* [Wikipedia - Sampling (signal processing)](https://en.wikipedia.org/wiki/Sampling_(signal_processing))

### Examples

```
>> AudioMeasurements(Audio({0.1, 0.2, 0.3, 0.4}, SampleRate -> 8), "Duration")
0.5

>> AudioSampleRate(Audio({0.1, -0.2, 0.3}, SampleRate -> 8000))
Quantity(8000,"Hertz")
```

### Related terms
[Audio](Audio.md), [AudioSampleRate](AudioSampleRate.md), [Periodogram](Periodogram.md), [ShortTimeFourier](ShortTimeFourier.md)
