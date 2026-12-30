## PowerDistribution

```
PowerDistribution(k, a)
```

> returns the power distribution with the density `a*k^a*x^(a-1)` on `0 < x <= 1/k`.

`k` and `a` are positive. The distribution function is `(k*x)^a`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Power law](https://en.wikipedia.org/wiki/Power_law)

### Examples

```
>> PDF(PowerDistribution(2, 3), x)
Piecewise({{24*x^2,0<x<=1/2}},0)

>> {Mean(PowerDistribution(2, 3)), Median(PowerDistribution(2, 3))}
{3/8,1/(2*2^(1/3))}
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `BetaDistribution`, [ParetoDistribution](ParetoDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PowerDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
