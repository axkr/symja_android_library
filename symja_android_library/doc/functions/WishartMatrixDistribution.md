## WishartMatrixDistribution

```
WishartMatrixDistribution(nu, sigma)
```

> returns the Wishart distribution of the symmetric matrices `Sum(z_i . z_i^T)` for `nu` independent normal vectors with the covariance matrix `sigma`.

`sigma` is symmetric positive definite and `nu > Length(sigma) - 1`. The mean is `nu*sigma`; `Variance` gives the variances of the entries. `RandomVariate` uses the Bartlett decomposition.

See
* [Wikipedia - Wishart distribution](https://en.wikipedia.org/wiki/Wishart_distribution)

### Examples

```
>> Mean(WishartMatrixDistribution(4, {{2, 1}, {1, 3}}))
{{8,4},{4,12}}

>> N(PDF(WishartMatrixDistribution(4, {{2, 1}, {1, 3}}), {{3, 1}, {1, 4}}))
0.00117781
```

### Related terms

[Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `MultinormalDistribution`, `ChiSquareDistribution`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of WishartMatrixDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L2200)
