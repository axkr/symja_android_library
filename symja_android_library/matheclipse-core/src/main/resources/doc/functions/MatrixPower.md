## MatrixPower

```
MatrixPower(matrix, n)
```

> computes the `n`th power of a `matrix`; `n` may also be a fraction or an inexact number.

See
* [Wikipedia - Matrix multiplication - Powers of a matrix](https://en.wikipedia.org/wiki/Matrix_multiplication#Powers_of_a_matrix)

### Examples

```
>> MatrixPower({{1, 2}, {1, 1}}, 10)
{{3363,4756},
 {2378,3363}}

>> MatrixPower({{1, 2}, {2, 5}}, -3)
{{169,-70},
 {-70,29}}

>> MatrixPower({{5.0,1.0,0},{-1,3,0},{0,1,4}}, 1/2)
{{2.25,0.25,0.0},{-0.25,1.75,0.0},{0.015625,0.265625,2.0}}
```

Argument {{1, 0}, {0}} at position 1 is not a non-empty rectangular matrix.

```
>> MatrixPower({{1, 0}, {0}}, 2)
MatrixPower({{1, 0}, {0}}, 2)
```

An element of the powers of this matrix gives the tribonacci numbers: [OEIS - A000073](https://oeis.org/A000073)

```
>> Table(MatrixPower({{1, 1, 1}, {1, 0, 0}, {0, 1, 0}}, n)[[1, 1]], {n, 1, 14})
{1,2,4,7,13,24,44,81,149,274,504,927,1705,3136}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MatrixPower](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LinearAlgebra.java#L7442)
