## BetaNegativeBinomialDistribution

```
BetaNegativeBinomialDistribution(alpha, beta, n)
```

> returns the beta negative binomial distribution: a negative binomial distribution of the failures before the `n`-th success whose success probability has the distribution `BetaDistribution(alpha, beta)`.

All parameters are positive. The mean is finite for `alpha > 1` and the variance for `alpha > 2`; otherwise they are `Infinity`. The distribution function adds the probabilities up to `Floor(k)`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Beta negative binomial distribution](https://en.wikipedia.org/wiki/Beta_negative_binomial_distribution)

### Examples

```
>> PDF(BetaNegativeBinomialDistribution(3, 2, 4), 1)
4/21

>> Mean(BetaNegativeBinomialDistribution(3, 2, 4))
4
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [NegativeBinomialDistribution](NegativeBinomialDistribution.md), `BetaDistribution`, `BetaBinomialDistribution`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BetaNegativeBinomialDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L686)
