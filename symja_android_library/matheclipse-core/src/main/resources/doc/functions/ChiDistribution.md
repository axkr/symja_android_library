## ChiDistribution

```
ChiDistribution(n)
```

> returns the chi distribution with `n` degrees of freedom: the length of a vector of `n` independent standard normal variables.

`n` is positive. The distribution function is `GammaRegularized(n/2, 0, x^2/2)`; `InverseCDF` and `RandomVariate` go through `InverseGammaRegularized`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Chi distribution](https://en.wikipedia.org/wiki/Chi_distribution)

### Examples

```
>> PDF(ChiDistribution(3), x)
Piecewise({{(Sqrt(2/Pi)*x^2)/E^(x^2/2),x>0}},0)

>> Mean(ChiDistribution(3))
2*Sqrt(2/Pi)

>> InverseCDF(ChiDistribution(3), 0.5)
1.53817
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `ChiSquareDistribution`, [NormalDistribution](NormalDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ChiDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
