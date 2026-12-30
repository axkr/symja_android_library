## DimensionReduction

```
DimensionReduction(data, n)
```

> gives the `DimensionReducerFunction` which reduces vectors like the rows of the matrix `data` to the dimension `n`.

```
DimensionReduction(data)
```

> takes the least dimension which keeps 95 percent of the variance.

```
DimensionReduction(data, n, prop)
```

> gives `"ReducerFunction"`, `"ReducedVectors"`, `"ReconstructedData"` or a list of them.

The option `Method` is

* `"Linear"` (default) or `"PrincipalComponentsAnalysis"` - the principal components of the data, after each column got the mean `0` and the standard deviation `1`
* `"LatentSemanticAnalysis"` - the singular vectors of the data themselves
* `"MultidimensionalScaling"` - the principal components of the data with their own scale, which keep the distances as well as possible

The signs of the components are not determined.

See
* [Wikipedia - Dimensionality reduction](https://en.wikipedia.org/wiki/Dimensionality_reduction)
* [Wikipedia - Principal component analysis](https://en.wikipedia.org/wiki/Principal_component_analysis)

### Examples

```
>> DimensionReduction({{1.0, 4, 2}, {2, 1, 7}, {5, 3, 3}, {8, 1, 0}}, 2)
DimensionReducerFunction(<|Method->Linear,InputDimension->3,Dimension->2|>)
```

### Related terms

[DimensionReduce](DimensionReduce.md), [DimensionReducerFunction](DimensionReducerFunction.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DimensionReduction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/DimensionReduction.java#L37)
