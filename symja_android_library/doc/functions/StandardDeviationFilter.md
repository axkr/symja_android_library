## StandardDeviationFilter

```
StandardDeviationFilter(data, r)
```

> replaces each element of a vector or matrix with the sample standard deviation of the elements up to `r` places away.

The neighbourhood is smaller at the ends; it needs at least 2 elements.

See
* [Wikipedia - Standard deviation](https://en.wikipedia.org/wiki/Standard_deviation)

### Examples

```
>> StandardDeviationFilter({1, 5, 2, 8, 3}, 1)
{2*Sqrt(2),Sqrt(13/3),3,Sqrt(31/3),5/Sqrt(2)}
```

### Related terms

[MeanFilter](MeanFilter.md), [MedianFilter](MedianFilter.md), [StandardDeviation](StandardDeviation.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of StandardDeviationFilter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FilterFunctions.java#L1044)
