## ArcSinDistribution

```
ArcSinDistribution({a, b})
```

> returns the arcsine distribution on the interval `(a, b)`.

`ArcSinDistribution()` is `ArcSinDistribution({0, 1})`. The distribution function is `2*ArcSin(Sqrt((x-a)/(b-a)))/Pi`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Arcsine distribution](https://en.wikipedia.org/wiki/Arcsine_distribution)

### Examples

```
>> PDF(ArcSinDistribution({0, 2}), 1/2)
2/(Sqrt(3)*Pi)

>> CDF(ArcSinDistribution(), 1/2)
1/2

>> Variance(ArcSinDistribution({1, 3}))
1/2
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `BetaDistribution`, [UniformDistribution](UniformDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ArcSinDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
