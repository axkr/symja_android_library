## BlockDiagonalMatrix

```
BlockDiagonalMatrix({b1, b2, ...})
```

> gives the matrix with the matrices `b1, b2, ...` on the diagonal and zeros elsewhere.

The blocks must be square matrices; otherwise the call stays unevaluated. Symja has no structured arrays; the result is the dense matrix.

### Examples

```
>> BlockDiagonalMatrix({{{7}}, {{1, 2}, {3, 4}}})
{{7,0,0},{0,1,2},{0,3,4}}

>> BlockDiagonalMatrix({{{1, 2}}, {{3}, {4}}})
BlockDiagonalMatrix({{{1,2}},{{3},{4}}})
```

### Related terms 
[DiagonalMatrix](DiagonalMatrix.md), `ArrayFlatten`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BlockDiagonalMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L105)
