## LevyDistribution

```
LevyDistribution(mu, sigma)
```

> returns the Lévy distribution with the location `mu` and the scale `sigma`.

`sigma` is positive. The distribution function is `Erfc(Sqrt(sigma/(2*(x-mu))))` for `x > mu`; the mean and the variance are `Infinity`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Lévy distribution](https://en.wikipedia.org/wiki/L%C3%A9vy_distribution)

### Examples

```
>> CDF(LevyDistribution(0, 1), 2.0)
0.4795

>> InverseCDF(LevyDistribution(0, 1), 0.5)
2.19811

>> Mean(LevyDistribution(0, 1))
Infinity
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [CauchyDistribution](CauchyDistribution.md), [NormalDistribution](NormalDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LevyDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
