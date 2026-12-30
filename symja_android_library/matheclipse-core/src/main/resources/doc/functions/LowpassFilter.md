## LowpassFilter

```
LowpassFilter(data, w)
```

> filters `data` with a lowpass of the cutoff frequency `w` in radians per sample.

`LowpassFilter(data, w, n)` uses a kernel of the length `n`, by default the length of the data, for a matrix the number of its rows: the ideal response times the exact Hamming window, normalized to the sum 1. Exact data and frequencies give exact results while these stay small; larger signals and matrices are filtered in machine numbers. A cutoff above `Pi` counts as `Pi`. The ends of the data are repeated. A matrix is filtered along both dimensions. The option `SampleRate -> r` divides the frequency by `r`.

See
* [Wikipedia - Low-pass filter](https://en.wikipedia.org/wiki/Low-pass_filter)

### Examples

```
>> LowpassFilter({1, 2, 3, 4, 5}, 0.3)
{1.31285,2.03662,3.0,3.96338,4.68715}

>> LowpassFilter({{1, 2, 3}, {4, 5, 6}}, 1)
{{1,3/2,5/2},{5/2,3,4}}
```

### Related terms

[HighpassFilter](HighpassFilter.md), [BandpassFilter](BandpassFilter.md), [BandstopFilter](BandstopFilter.md), `GaussianFilter`, [ListConvolve](ListConvolve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LowpassFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SignalFunctions.java#L343)
