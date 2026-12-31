## BandpassFilter

```
BandpassFilter(data, {w1, w2})
```

> filters `data` with a bandpass of the frequencies from `w1` to `w2` in radians per sample.

The other arguments are those of `LowpassFilter`.

See
* [Wikipedia - Band-pass filter](https://en.wikipedia.org/wiki/Band-pass_filter)

### Examples

```
>> BandpassFilter({1, 2, 3, 4, 5}, {0.1, 0.3})
{0.18548,0.288059,0.424492,0.560924,0.663504}
```

### Related terms

[LowpassFilter](LowpassFilter.md), [HighpassFilter](HighpassFilter.md), [BandstopFilter](BandstopFilter.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of BandpassFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SignalFunctions.java#L343)
