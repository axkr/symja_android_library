## HighpassFilter

```
HighpassFilter(data, w)
```

> filters `data` with a highpass of the cutoff frequency `w` in radians per sample.

The arguments are those of `LowpassFilter`; the kernel is the ideal highpass response times the exact Hamming window.

See
* [Wikipedia - High-pass filter](https://en.wikipedia.org/wiki/High-pass_filter)

### Examples

```
>> HighpassFilter({1, 2, 3, 4, 5}, 0.3)
{0.719879,1.56545,2.35989,3.15434,3.99991}
```

### Related terms

[LowpassFilter](LowpassFilter.md), [BandpassFilter](BandpassFilter.md), [BandstopFilter](BandstopFilter.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of HighpassFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SignalFunctions.java#L343)
