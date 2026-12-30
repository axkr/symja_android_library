## NegativeMultinomialDistribution

```
NegativeMultinomialDistribution(n, {p1, p2, ..., pm})
```

> returns the negative multinomial distribution of the counts of the outcomes with the probabilities `p_i` before the `n`-th outcome with the probability `1 - Total(p)`.

`n > 0` and `Total(p) < 1`. `RandomVariate` draws Poisson counts with a gamma distributed rate.

See
* [Wikipedia - Negative multinomial distribution](https://en.wikipedia.org/wiki/Negative_multinomial_distribution)

### Examples

```
>> PDF(NegativeMultinomialDistribution(3, {1/4, 1/5}), {1, 2})
3993/80000

>> Mean(NegativeMultinomialDistribution(3, {1/4, 1/5}))
{15/11,12/11}
```

### Related terms

[Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [NegativeBinomialDistribution](NegativeBinomialDistribution.md), [MultinomialDistribution](MultinomialDistribution.md), [Covariance](Covariance.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of NegativeMultinomialDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L2138)
