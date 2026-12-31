## TTest

```
TTest(real-vector)
```

> Returns the *observed significance level*, or *p-value*, associated with a one-sample, two-tailed t-test comparing the mean of the input vector with the constant <code>0.0</code>.

```
TTest({real-vector1, real-vector2})
```

> Returns the *observed significance level*, or *p-value*, associated with a two-sample, two-tailed t-test comparing the means of the input vectors, under the assumption that the two samples are drawn from subpopulations with equal variances.

```
TTest(data, mu)
```

> Tests against the mean `mu` instead of `0.0`, and for two vectors against the difference `mu` of their means.

### Examples

```
>> TTest({4.1,5.3,4.7,5.9,5.0}, 5)
1.0
```

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of TTest](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StatisticsFunctions.java#L6991)
