## Det

```
Det(matrix)
```

> computes the determinant of the `matrix`.

See:
* [Wikipedia - Determinant](https://en.wikipedia.org/wiki/Determinant)
* [Wikipedia - Row echelon form](https://en.wikipedia.org/wiki/Row_echelon_form)
* [Wikipedia - Bareiss algorithm](https://en.wikipedia.org/wiki/Bareiss_algorithm)

### Examples

```
>> Det({{1, 1, 0}, {1, 0, 1}, {0, 1, 1}})
-2
```

Symbolic determinant:

```
>> Det({{a, b, c}, {d, e, f}, {g, h, i}})
-c*e*g+b*f*g+c*d*h-a*f*h-b*d*i+a*e*i 
```

The determinant of the matrix of the greatest common divisors of the row and column numbers: [OEIS - A001088](https://oeis.org/A001088)

```
>> Table(Det(Table(GCD(i, j), {i, n}, {j, n})), {n, 1, 10})
{1,1,2,4,16,32,192,768,4608,18432}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Det](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LinearAlgebra.java#L1412) 
