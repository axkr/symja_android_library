## NegativeBinomialDistribution

```
NegativeBinomialDistribution(n, p)
```

> returns the negative binomial distribution of the number of failures before the `n`-th success in trials with the success probability `p`.

`n >= 0` and `0 < p <= 1`; `n` need not be an integer. The distribution function is `BetaRegularized(p, n, 1+Floor(k))`. `InverseCDF` and `RandomVariate` add the probabilities from `0` on for numeric parameters. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Negative binomial distribution](https://en.wikipedia.org/wiki/Negative_binomial_distribution)

### Examples

```
>> PDF(NegativeBinomialDistribution(3, 1/4), 2)
27/512

>> CDF(NegativeBinomialDistribution(3, 1/4), 2)
53/512

>> {Mean(NegativeBinomialDistribution(n, p)), Variance(NegativeBinomialDistribution(n, p))}
{(n*(1-p))/p,(n*(1-p))/p^2}

>> InverseCDF(NegativeBinomialDistribution(3, 1/4), 0.6)
9
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [PascalDistribution](PascalDistribution.md), [GeometricDistribution](GeometricDistribution.md), [BinomialDistribution](BinomialDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of NegativeBinomialDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L686)
