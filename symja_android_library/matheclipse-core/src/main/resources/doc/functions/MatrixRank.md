## MatrixRank

```
MatrixRank(matrix)
```

> returns the rank of `matrix`.

```
MatrixRank(matrix, Tolerance -> t)
```

> counts the singular values which aren't smaller than `t` times the largest one.

For a matrix with inexact numbers the default tolerance follows from the precision of the numbers; for machine numbers it is `100*$MachineEpsilon`, for numbers with `p` digits `10^(-p)`. An exact matrix has an exact rank, which no tolerance changes.
 
See
* [Wikipedia - Rank (linear algebra](https://en.wikipedia.org/wiki/Rank_%28linear_algebra%29)

### Examples

```
>> MatrixRank({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})
2
>> MatrixRank({{1, 1, 0}, {1, 0, 1}, {0, 1, 1}})
3
>> MatrixRank({{a, b}, {3 a, 3 b}})
1
>> MatrixRank({{1.0, 0.0}, {0.0, 1.0*^-6}})
2
>> MatrixRank({{1.0, 0.0}, {0.0, 1.0*^-6}}, Tolerance -> 1.0*^-4)
1
```

Argument `{{1, 0}, {0}}` at position `1` is not a non-empty rectangular matrix.

```
>> MatrixRank({{1, 0}, {0}})
MatrixRank({{1, 0}, {0}})
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MatrixRank](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LinearAlgebra.java#L7676)
