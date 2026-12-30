## JordanReduce

```
JordanReduce(m)
```

> gives the Jordan canonical form of the square matrix `m`.

Each block has the eigenvalue on the diagonal and `1` above it. Distinct eigenvalues keep the order of `Eigenvalues`; otherwise the eigenvalues are sorted by real and imaginary part and the blocks of one eigenvalue by size.

### Examples

```
>> JordanReduce({{3, 0, 0}, {0, 5, 0}, {0, 0, 1}})
{{5,0,0},{0,3,0},{0,0,1}}

>> JordanReduce({{2, 1, 0}, {0, 2, 0}, {0, 0, 2}})
{{2,0,0},{0,2,1},{0,0,2}}

>> JordanReduce({{5, 4}, {1, 2}})
{{6,0},{0,1}}
```

### Related terms 
[JordanDecomposition](JordanDecomposition.md), [FrobeniusReduce](FrobeniusReduce.md), [Eigenvalues](Eigenvalues.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of JordanReduce](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixDecompositionFunctions.java#L331)
