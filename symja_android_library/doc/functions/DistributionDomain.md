## DistributionDomain

```
DistributionDomain(dist)
```

> returns the set of values of a random variable with the distribution `dist`.

The domain of a univariate distribution is read from the conditions of its density `PDF(dist, x)`; a density without conditions is positive everywhere.

* A continuous distribution gives `Interval({lo, hi})`.
* A discrete distribution gives the span `lo ;; hi` of its integer values.
* An empirical distribution gives the sorted list of its values, a `CategoricalDistribution` the list of its categories.
* A `TruncatedDistribution` gives the domain of its distribution cut to the truncation range.
* A `TransformedDistribution` of a continuous distribution gives the range of the function on the domain of the distribution.
* A multivariate distribution gives the list of the domains of its components.

`DistributionDomain` stays unevaluated for an expression which is no distribution, for invalid parameters, and for a distribution whose density has no closed form.

### Examples

```
>> DistributionDomain(WeibullDistribution(a, b, m))
Interval({m,Infinity})

>> DistributionDomain(TriangularDistribution({a, b}, c))
Interval({a,b})

>> {DistributionDomain(BinomialDistribution(4, 1/5)), DistributionDomain(PoissonDistribution(7)), DistributionDomain(BinomialDistribution(n, p))}
{0;;4,0;;Infinity,0;;n}

>> DistributionDomain(SkellamDistribution(2, 5))
-Infinity;;Infinity

>> DistributionDomain(TruncatedDistribution({-1, 3}, ExponentialDistribution(2)))
Interval({0,3})

>> DistributionDomain(TransformedDistribution(Exp(y), Distributed(y, NormalDistribution(1, 2))))
Interval({0,Infinity})

>> DistributionDomain(ProductDistribution(GammaDistribution(2, 3), GeometricDistribution(1/3)))
{Interval({0,Infinity}),0;;Infinity}

>> DistributionDomain(DirichletDistribution({2, 1, 1, 4}))
{Interval({0,1}),Interval({0,1}),Interval({0,1})}
```

### Related terms
[PDF](PDF.md), [Probability](Probability.md), [RandomVariate](RandomVariate.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DistributionDomain](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/DistributionDomain.java#L30)
