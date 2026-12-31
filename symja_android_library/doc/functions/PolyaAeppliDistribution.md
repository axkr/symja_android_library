## PolyaAeppliDistribution

```
PolyaAeppliDistribution(theta, p)
```

> returns the Pólya-Aeppli distribution: the sum of a Poisson distributed number, with the mean `theta`, of geometric variables starting at 1 with the success probability `1-p`.

`theta > 0` and `0 < p < 1`. The probability of `k >= 1` is `E^(-theta)*theta*(1-p)*p^(k-1)*Hypergeometric1F1(1-k, 2, -theta*(1-p)/p)`.

See
* [Wikipedia - Geometric Poisson distribution](https://en.wikipedia.org/wiki/Geometric_Poisson_distribution)

### Examples

```
>> PDF(PolyaAeppliDistribution(2, 1/3), 3)
92/(81*E^2)

>> {Mean(PolyaAeppliDistribution(2, 1/3)), Variance(PolyaAeppliDistribution(2, 1/3))}
{3,6}
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [PoissonDistribution](PoissonDistribution.md), [GeometricDistribution](GeometricDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PolyaAeppliDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L686)
