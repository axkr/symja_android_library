## BirnbaumSaundersDistribution

```
BirnbaumSaundersDistribution(alpha, lambda)
```

> returns the Birnbaum-Saunders (fatigue life) distribution with the shape `alpha` and the rate `lambda`.

The distribution function is that of the standard normal distribution at `(Sqrt(lambda*x)-1/Sqrt(lambda*x))/alpha`; the median is `1/lambda`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Birnbaum-Saunders distribution](https://en.wikipedia.org/wiki/Birnbaum%E2%80%93Saunders_distribution)

### Examples

```
>> CDF(BirnbaumSaundersDistribution(1/2, 2), 0.5)
0.5

>> Mean(BirnbaumSaundersDistribution(1/2, 2))
9/16
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `InverseGaussianDistribution`, [NormalDistribution](NormalDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BirnbaumSaundersDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
