## TukeyLambdaDistribution

```
TukeyLambdaDistribution(lambda)
```

> returns the Tukey lambda distribution with the shape `lambda`, defined by its quantile `(p^lambda-(1-p)^lambda)/lambda` (`Log(p/(1-p))` for `lambda == 0`).

`TukeyLambdaDistribution(lambda, mu, sigma)` shifts it by `mu` and scales it by `sigma`. The mean exists for `lambda > -1`, the variance for `lambda > -1/2`; otherwise they are `Indeterminate`. `CDF` and `PDF` of a number are found by solving the quantile for the probability; for a symbol they stay unevaluated. `RandomVariate` samples through the quantile.

See
* [Wikipedia - Tukey lambda distribution](https://en.wikipedia.org/wiki/Tukey_lambda_distribution)

### Examples

```
>> InverseCDF(TukeyLambdaDistribution(1/2), 4/5)
2/Sqrt(5)

>> CDF(TukeyLambdaDistribution(1/2), 0.894427)
0.8

>> Variance(TukeyLambdaDistribution(0, 1, 2))
4/3*Pi^2
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `LogisticDistribution`, [WakebyDistribution](WakebyDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TukeyLambdaDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L544)
