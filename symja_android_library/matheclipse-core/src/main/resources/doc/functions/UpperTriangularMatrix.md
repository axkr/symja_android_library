## UpperTriangularMatrix

```
UpperTriangularMatrix(m)
```

> gives the upper triangular matrix `m`.

A matrix with non-zero entries below the diagonal gives the message `utmat` and stays unevaluated. Symja has no structured arrays; the result is the dense matrix.

### Examples

```
>> UpperTriangularMatrix({{4, 1, 2}, {0, 5, 3}, {0, 0, 6}})
{{4,1,2},{0,5,3},{0,0,6}}
```

### Related terms 
[LowerTriangularMatrix](LowerTriangularMatrix.md), [UpperTriangularize](UpperTriangularize.md), [LUDecomposition](LUDecomposition.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of UpperTriangularMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L166)
