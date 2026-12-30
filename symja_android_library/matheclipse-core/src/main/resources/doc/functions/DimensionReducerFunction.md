## DimensionReducerFunction

```
DimensionReducerFunction(...)
```

> is the function which `DimensionReduction` gives. `r(x)` is the reduced vector of `x` or the list of the reduced vectors of a matrix, and `r(x, "ReconstructedData")` the vector of the original dimension which belongs to it.

`Information(r, prop)` gives the properties `"Dimension"` (of the reduced vectors), `"InputDimension"` and `"Method"`.

### Examples

```
>> r = DimensionReduction({{1.0, 4, 2}, {2, 1, 7}, {5, 3, 3}, {8, 1, 0}}, 2); Length(r({2, 1, 7}))
2
```

### Related terms

[DimensionReduction](DimensionReduction.md), [DimensionReduce](DimensionReduce.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DimensionReducerFunction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/DimensionReduction.java#L137)
