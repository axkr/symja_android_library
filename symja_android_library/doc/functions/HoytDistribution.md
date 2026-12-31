## HoytDistribution

```
HoytDistribution(q, omega)
```

> returns the Hoyt (Nakagami-q) distribution with the shape `q` and the spread `omega`.

`0 < q <= 1` and `omega > 0`; `q == 1` is the Rayleigh distribution. The mean is given through `EllipticE(1-q^2)`, and the second moment is `omega`.

See
* [Wikipedia - Nakagami distribution](https://en.wikipedia.org/wiki/Nakagami_distribution)

### Examples

```
>> N(Mean(HoytDistribution(1/2, 2)))
1.22226
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `RayleighDistribution`, [NakagamiDistribution](NakagamiDistribution.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of HoytDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
