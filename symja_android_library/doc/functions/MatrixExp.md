## MatrixExp

```
MatrixExp(matrix)
```

> computes the matrix exponential of the square `matrix`.
 
See
* [Wikipedia - Matrix exponential](https://en.wikipedia.org/wiki/Matrix_exponential)
* [Wikipedia - Logarithm of a matrix](https://en.wikipedia.org/wiki/Logarithm_of_a_matrix)

### Examples

```
>> MatrixExp({{3.4, 1.2}, {0.001, -0.9}}) 
{{29.97054,8.24991}, 
 {0.00687492,0.408375}}
```

A matrix of machine numbers is scaled by a power of `2`, and the exponential of the scaled matrix is squared again. A matrix of numbers with more digits is computed with these digits. Exact entries beside machine numbers are converted to machine numbers.

### Related terms 
[JordanDecomposition](JordanDecomposition.md), [MatrixFunction](MatrixFunction.md), [MatrixLog](MatrixLog.md), [SchurDecomposition](SchurDecomposition.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MatrixExp](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/MatrixExp.java#L29)
