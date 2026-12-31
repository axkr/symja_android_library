## DiagonalizableMatrixQ

```
DiagonalizableMatrixQ(m)
```

> gives `True` if the square matrix `m` is diagonalizable over the complex numbers, and `False` otherwise.

The test checks that the minimal polynomial, the last invariant factor, has no multiple root. Inexact matrices are rationalized first. For symbolic entries the answer is the one for generic values of the symbols.

### Examples

```
>> DiagonalizableMatrixQ({{a,b},{c,d}})
True

>> DiagonalizableMatrixQ({{a,1,0},{0,a,0},{0,0,b}})
False

>> DiagonalizableMatrixQ({{3, 1}, {0, 3}})
False

>> DiagonalizableMatrixQ({{0, -1}, {1, 0}})
True

>> DiagonalizableMatrixQ({{2, 1, 0}, {0, 2, 0}, {0, 0, 2}})
False
```

### Related terms 
[JordanReduce](JordanReduce.md), [Eigenvectors](Eigenvectors.md), [MatrixQ](MatrixQ.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DiagonalizableMatrixQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixDecompositionFunctions.java#L614)
