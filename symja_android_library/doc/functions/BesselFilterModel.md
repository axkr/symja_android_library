## BesselFilterModel

```
BesselFilterModel(n, s)
```

> gives the `TransferFunctionModel` in the variable `s` of the lowpass Bessel filter, whose group delay is maximally flat, of the order `n` with the cutoff frequency `1`.

```
BesselFilterModel({"type", n, wc}, s)
```

> gives a `"Lowpass"` or `"Highpass"` filter with the cutoff frequency `wc`.

```
BesselFilterModel({"type", n, {w1, w2}}, s)
```

> gives a `"Bandpass"` or `"Bandstop"` filter with the cutoff frequencies `w1` and `w2`. `{{w, q}}` instead of `{w1, w2}` gives the center frequency and the quality factor.

The attenuation at the cutoff frequencies is `10*Log10(2)`, about 3.01 decibels. An exact specification with a cutoff frequency gives exact values, an order alone machine numbers. The exact values contain a `Root` object from the order `5` on.

See
* [Wikipedia - Bessel filter](https://en.wikipedia.org/wiki/Bessel_filter)

### Examples

```
>> BesselFilterModel(3, s)
```

```
>> BesselFilterModel({"Highpass", 2, 5.0}, s)
```

### Related terms

[Chebyshev1FilterModel](Chebyshev1FilterModel.md), [Chebyshev2FilterModel](Chebyshev2FilterModel.md), [EllipticFilterModel](EllipticFilterModel.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of BesselFilterModel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FilterDesign.java#L57)
