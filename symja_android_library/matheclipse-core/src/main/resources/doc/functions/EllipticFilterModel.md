## EllipticFilterModel

```
EllipticFilterModel(n, s)
```

> gives the `TransferFunctionModel` in the variable `s` of the lowpass elliptic filter, with ripples in the passband and the stopband, of the order `n` with the cutoff frequency `1`.

```
EllipticFilterModel({"type", n, wc}, s)
```

> gives a `"Lowpass"` or `"Highpass"` filter with the cutoff frequency `wc`.

```
EllipticFilterModel({"type", n, {w1, w2}}, s)
```

> gives a `"Bandpass"` or `"Bandstop"` filter with the cutoff frequencies `w1` and `w2`. `{{w, q}}` instead of `{w1, w2}` gives the center frequency and the quality factor.

```
EllipticFilterModel({"Lowpass", {wp, ws}, {ap, as}}, s)
```

> gives the filter of the least order with an attenuation of at most `ap` decibels up to the frequency `wp` and at least `as` decibels from the frequency `ws` on.

The attenuation at the cutoff frequencies is `10*Log10(2)`, about 3.01 decibels. An exact specification with a cutoff frequency gives exact values, an order alone machine numbers.

For orders above about 16 some zeros and poles are closer to the cutoff frequency than machine numbers can tell apart. An inexact cutoff frequency with more digits, as in `EllipticFilterModel({20, N(1, 50)}, s)`, gives a model which is correct there, too.

The other types with attenuations are `{"Highpass", {ws, wp}, {as, ap}}`, `{"Bandpass", {ws1, wp1, wp2, ws2}, {as, ap}}` and `{"Bandstop", {wp1, ws1, ws2, wp2}, {ap, as}}`.

See
* [Wikipedia - Elliptic filter](https://en.wikipedia.org/wiki/Elliptic_filter)

### Examples

```
>> EllipticFilterModel(2, s)
```

```
>> EllipticFilterModel({"Bandpass", {1.0, 2.0, 4.0, 7.0}, {40, 1}}, s)
```

### Related terms

[BesselFilterModel](BesselFilterModel.md), [Chebyshev1FilterModel](Chebyshev1FilterModel.md), [Chebyshev2FilterModel](Chebyshev2FilterModel.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of EllipticFilterModel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FilterDesign.java#L57)
