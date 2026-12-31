## LearnDistribution

```
LearnDistribution({x1, x2, ...})
```

> gives a `LearnedDistribution` which is fitted to the examples `x1, x2, ...`: numbers, vectors of numbers or other expressions.

The option `Method` is

* `"Multinormal"` - the normal distribution with the largest likelihood: the mean of the examples and their covariance with the divisor `n`
* `"GaussianMixture"` - a mixture of normal distributions; without the suboption `"ComponentsNumber"` the Bayesian information criterion decides their number
* `"KernelDensityEstimation"` - a normal distribution around each of the examples, with the bandwidth of Silverman's rule; the default for numbers and, if there are at most 2000, for vectors of numbers
* `"ContingencyTable"` - the relative frequencies of the examples, after the suboption `"AdditiveSmoothing"` (default `0.001`) was added to each count; for vectors also the combinations of their components which are not among the examples count, so that long vectors may need `"AdditiveSmoothing" -> 0`; the default for examples with strings or symbols

See
* [Wikipedia - Mixture model](https://en.wikipedia.org/wiki/Mixture_model)
* [Wikipedia - Kernel density estimation](https://en.wikipedia.org/wiki/Kernel_density_estimation)

### Examples

```
>> d = LearnDistribution({2, 4, 4, 6}, Method->"Multinormal")
LearnedDistribution(<|Method->Multinormal,ExampleNumber->4,Distribution->NormalDistribution(4.0,1.41421)|>)
```

```
>> {Mean(d), Variance(d)}
{4.0,2.0}
```

```
>> PDF(LearnDistribution({"red", "blue", "red", "red"}), "red")
0.749875
```

### Related terms

[LearnedDistribution](LearnedDistribution.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LearnDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/LearnDistribution.java#L36)
