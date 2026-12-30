## HypoexponentialDistribution

```
HypoexponentialDistribution({lambda1, lambda2, ...})
```

> returns the distribution of the sum of independent exponentially distributed values with the rates `lambda1, lambda2, ...`.

The density and the distribution function come from the partial fractions of the Laplace transform `Product(lambda_i/(s+lambda_i))`: for distinct rates the density is `Sum(c_i*lambda_i*E^(-lambda_i*x))` with `c_i = Product(lambda_j/(lambda_j-lambda_i), j != i)`, for `n` equal rates it is the Erlang density `lambda^n*x^(n-1)*E^(-lambda*x)/(n-1)!`. The quantile of a probability is found numerically.

See
* [Wikipedia - Hypoexponential distribution](https://en.wikipedia.org/wiki/Hypoexponential_distribution)

### Examples

```
>> PDF(HypoexponentialDistribution({2, 5}), x)
Piecewise({{-10/(3*E^(5*x))+10/(3*E^(2*x)),x>0}},0)

>> CDF(HypoexponentialDistribution({2, 5}), x)
Piecewise({{1+2/(3*E^(5*x))-5/(3*E^(2*x)),x>0}},0)
```

### Related terms

[ExponentialDistribution](ExponentialDistribution.md), [StandbyDistribution](StandbyDistribution.md), [PDF](PDF.md), [CDF](CDF.md), [Mean](Mean.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of HypoexponentialDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StatisticsContinousDistribution.java#L11412)
