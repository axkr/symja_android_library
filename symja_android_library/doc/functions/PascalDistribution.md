## PascalDistribution

```
PascalDistribution(n, p)
```

> returns the Pascal distribution of the number of trials up to the `n`-th success in trials with the success probability `p`.

`n` is a positive integer and `0 < p <= 1`. It is the `NegativeBinomialDistribution(n, p)` shifted by `n`; its support starts at `n`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Negative binomial distribution](https://en.wikipedia.org/wiki/Negative_binomial_distribution)

### Examples

```
>> PDF(PascalDistribution(3, 1/4), 5)
27/512

>> CDF(PascalDistribution(3, 1/4), 5)
53/512

>> Mean(PascalDistribution(n, p))
n/p
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [NegativeBinomialDistribution](NegativeBinomialDistribution.md), [GeometricDistribution](GeometricDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PascalDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L686)
