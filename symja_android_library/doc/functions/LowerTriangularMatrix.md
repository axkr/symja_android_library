## LowerTriangularMatrix

```
LowerTriangularMatrix(m)
```

> gives the lower triangular matrix `m`.

A matrix with non-zero entries above the diagonal gives the message `ltmat` and stays unevaluated. Symja has no structured arrays; the result is the dense matrix.

### Examples

```
>> LowerTriangularMatrix({{1, 0}, {5, 2}})
{{1,0},{5,2}}

>> LowerTriangularMatrix({{1, 3}, {5, 2}})
LowerTriangularMatrix({{1,3},{5,2}})
```

### Related terms 
[UpperTriangularMatrix](UpperTriangularMatrix.md), [LowerTriangularize](LowerTriangularize.md), [LUDecomposition](LUDecomposition.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LowerTriangularMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L166)
