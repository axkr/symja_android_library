## DimensionReduce

```
DimensionReduce(data, n)
```

> gives the vectors of the dimension `n` which the rows of the matrix `data` are reduced to.

```
DimensionReduce(data)
```

> takes the least dimension which keeps 95 percent of the variance.

`data` may also be a list of numbers. If `n` is greater than the dimension of the data, the additional components are `0`.

The option `Method` has the values of `DimensionReduction`.

See
* [Wikipedia - Dimensionality reduction](https://en.wikipedia.org/wiki/Dimensionality_reduction)

### Examples

```
>> Dimensions(DimensionReduce({{1, 2, 3}, {2, 4, 6.1}, {3, 6.1, 9}, {5, 10, 15}}))
{4,1}
```

### Related terms

[DimensionReduction](DimensionReduction.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DimensionReduce](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/DimensionReduction.java#L37)
