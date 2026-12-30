## TsallisQGaussianDistribution

```
TsallisQGaussianDistribution(mu, sigma, q)
```

> returns the Tsallis q-Gaussian distribution with the location `mu`, the scale `sigma` and the shape `q`.

`sigma > 0` and `q < 3`. For `q < 1` the support is `Abs(x-mu) < sigma*Sqrt(2/(1-q))`, `q == 1` gives `NormalDistribution(mu, sigma)`, and `1 < q < 3` a heavy-tailed distribution on all reals. The mean exists for `q < 2`. The variance is `2*sigma^2/(5-3*q)` for `q < 5/3` and `Infinity` up to `q < 2`.

See
* [Wikipedia - q-Gaussian distribution](https://en.wikipedia.org/wiki/Q-Gaussian_distribution)

### Examples

```
>> PDF(TsallisQGaussianDistribution(2, 3, 1), x)
1/(3*E^((2-x)^2/18)*Sqrt(2*Pi))

>> Variance(TsallisQGaussianDistribution(2, 3, 1/3))
9/2
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [NormalDistribution](NormalDistribution.md), [StudentTDistribution](StudentTDistribution.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of TsallisQGaussianDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
