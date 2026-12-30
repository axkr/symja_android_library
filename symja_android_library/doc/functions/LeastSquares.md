## LeastSquares

```
LeastSquares(matrix, right)
```

> solves the linear least-squares problem 'matrix . x = right'. If `right` is a matrix, each of its columns is a right hand side, and the solutions are the columns of the result.

### Examples

```
>> LeastSquares(Table(Complex(i,Rational(2 * i + 2 + j, 1 + 9 * i + j)),{i,0,3},{j,0,2}), {1,1,1,1})
{-1577780898195/827587904419-I*11087326045520/827587904419,35583840059240/5793115330933+I*275839049310660/5793115330933,-3352155369084/827587904419-I*28321055437140/827587904419}

>> LeastSquares({{1,2},{3,4},{5,6}}, {{1,0},{0,1},{0,0}})
{{-4/3,-1/3},{13/12,1/3}}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LeastSquares](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LinearAlgebra.java#L6177)
