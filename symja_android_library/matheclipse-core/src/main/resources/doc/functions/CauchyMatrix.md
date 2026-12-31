## CauchyMatrix

```
CauchyMatrix(x, y)
```

> gives the matrix with the entries `1/(x(i) + y(j))`.

```
CauchyMatrix(x)
```

> is `CauchyMatrix(x, x)`.

Symja has no structured arrays; the result is the dense matrix.

### Examples

```
>> CauchyMatrix({1, 3}, {2, 4, 6})
{{1/3,1/5,1/7},{1/5,1/7,1/9}}

>> CauchyMatrix({a, b})
{{1/(2*a),1/(a+b)},{1/(a+b),1/(2*b)}}
```

The inverse determinants of the matrices with the elements `1/(i + j)`: [OEIS - A067689](https://oeis.org/A067689)

```
>> Table(1/Det(CauchyMatrix(Range(n))), {n, 1, 6})
{2,72,43200,423360000,67212633600000,172153600393420800000}
```

### Related terms 
[HilbertMatrix](HilbertMatrix.md), [Table](Table.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CauchyMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L205)
