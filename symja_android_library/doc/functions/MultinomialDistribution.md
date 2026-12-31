## MultinomialDistribution

```
MultinomialDistribution(n, {p1, p2, ..., pm})
```

> returns the multinomial distribution of the counts of `m` outcomes with the probabilities `p_i` in `n` trials.

The points are vectors of `m` counts adding up to `n`. `Covariance` gives `n*(DiagonalMatrix(p)-Outer(Times, p, p))`. `CDF` of a point `x` adds up the probabilities of the integer points `0 <= y <= x`. `RandomVariate` draws the counts as binomial counts of what is left.

See
* [Wikipedia - Multinomial distribution](https://en.wikipedia.org/wiki/Multinomial_distribution)

### Examples

```
>> PDF(MultinomialDistribution(4, {1/2, 1/3, 1/6}), {2, 1, 1})
1/6

>> Mean(MultinomialDistribution(4, {1/2, 1/3, 1/6}))
{2,4/3,2/3}
```

### Related terms

[Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [BinomialDistribution](BinomialDistribution.md), [Covariance](Covariance.md), [NegativeMultinomialDistribution](NegativeMultinomialDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MultinomialDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L2138)
