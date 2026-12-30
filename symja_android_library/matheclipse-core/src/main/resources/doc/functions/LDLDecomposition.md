## LDLDecomposition

```
LDLDecomposition(m)
```

> gives `{l, d}` with a lower triangular `l` with ones on the diagonal and a diagonal matrix `d`, such that `m == l . d . ConjugateTranspose(l)` for the Hermitian matrix `m`.

A matrix which isn't known to be Hermitian, like a symmetric matrix with symbolic entries, gives the message `herm` and stays unevaluated. If a pivot is 0 while the entries below it are not, the matrix has no LDL decomposition without pivoting and the call stays unevaluated. Symja has no structured arrays; the result is the dense matrix.

### Examples

```
>> LDLDecomposition({{9, 3, -6}, {3, 5, 2}, {-6, 2, 14}})
{{{1,0,0},{1/3,1,0},{-2/3,1,1}},
{{9,0,0},
 {0,4,0},
 {0,0,6}}}

>> LDLDecomposition({{1, 2}, {3, 4}})
LDLDecomposition(
{{1,2},
 {3,4}})

>> Module({ld = LDLDecomposition({{9, 3, -6}, {3, 5, 2}, {-6, 2, 14}})}, ld[[1]] . ld[[2]] . Transpose(ld[[1]]))
{{9,3,-6},
 {3,5,2},
 {-6,2,14}}
```

### Related terms 
[CholeskyDecomposition](CholeskyDecomposition.md), [LUDecomposition](LUDecomposition.md), [HermitianMatrixQ](HermitianMatrixQ.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LDLDecomposition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixDecompositionFunctions.java#L263)
