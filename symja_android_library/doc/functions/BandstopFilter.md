## BandstopFilter

```
BandstopFilter(data, {w1, w2})
```

> filters `data` with a filter which removes the frequencies from `w1` to `w2` in radians per sample.

The other arguments are those of `LowpassFilter`.

See
* [Wikipedia - Band-stop filter](https://en.wikipedia.org/wiki/Band-stop_filter)

### Examples

```
>> BandstopFilter({1, 2, 3, 4, 5}, {0.1, 0.3})
{0.81452,1.71194,2.57551,3.43908,4.3365}
```

### Related terms

[LowpassFilter](LowpassFilter.md), [HighpassFilter](HighpassFilter.md), [BandpassFilter](BandpassFilter.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of BandstopFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SignalFunctions.java#L343)
