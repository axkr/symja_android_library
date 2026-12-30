## LearnedDistribution

```
LearnedDistribution(...)
```

> is the distribution which `LearnDistribution` gives. It can be used in `PDF`, `RandomVariate`, `Mean`, `Variance` and `Covariance`, for numbers also in `CDF` and `Quantile`. The distribution of a contingency table can be used in `PDF`, `RandomVariate`, `Probability` and `Expectation`; for vectors these two take a list of variables, one for each component.

`Information(d, prop)` gives the properties `"Distribution"`, `"ExampleNumber"` and `"Method"`.

### Examples

```
>> Information(LearnDistribution({True, False, True}), "Method")
ContingencyTable
```

### Related terms

[LearnDistribution](LearnDistribution.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LearnedDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/LearnedDistribution.java#L37)
