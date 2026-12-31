## DirichletDistribution

```
DirichletDistribution({alpha1, alpha2, ..., alpham})
```

> returns the Dirichlet distribution of the points `{x1, ..., x(m-1)}` with positive coordinates whose sum is below `1`; the last share is `1 - Total(x)`.

The `alpha_i` are positive. `RandomVariate` normalizes gamma distributed variables.

See
* [Wikipedia - Dirichlet distribution](https://en.wikipedia.org/wiki/Dirichlet_distribution)

### Examples

```
>> PDF(DirichletDistribution({2, 3, 4}), {1/4, 1/2})
105/32

>> Mean(DirichletDistribution({2, 3, 4}))
{2/9,1/3}
```

### Related terms

[Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `BetaDistribution`, [Covariance](Covariance.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DirichletDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L2200)
