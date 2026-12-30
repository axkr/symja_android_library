## PERTDistribution

```
PERTDistribution({a, b}, m)
```

> returns the PERT distribution on `(a, b)` with the mode `m`.

It is a Beta distribution rescaled to `(a, b)` with the exponents `1+g*(m-a)/(b-a)` and `1+g*(b-m)/(b-a)`. `PERTDistribution({a, b}, m, g)` sets the shape `g`, which is `4` by default; a larger `g` gathers the distribution closer around `m`. The mean is `(a+g*m+b)/(g+2)`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - PERT distribution](https://en.wikipedia.org/wiki/PERT_distribution)

### Examples

```
>> {Mean(PERTDistribution({0, 10}, 3)), Variance(PERTDistribution({0, 10}, 3))}
{11/3,209/63}

>> Mean(PERTDistribution({0, 10}, 3, 2))
4

>> CDF(PERTDistribution({0, 10}, 3), 3.0)
0.398028
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `BetaDistribution`, `TriangularDistribution`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PERTDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
