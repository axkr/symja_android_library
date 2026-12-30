## SingularValueDecomposition

```
SingularValueDecomposition(matrix)
```

> calculates the singular value decomposition for the `matrix`.

`SingularValueDecomposition` returns `u`, `s`, `v` such that `matrix == u . s . ConjugateTranspose(v)`,
`u' u=1`, `v' v=1`, and `s` is diagonal with the singular values in decreasing order.

A real or complex matrix of arbitrary-precision numbers is decomposed in the least precision of its entries by one-sided Jacobi rotations; `u` and `v` are then square and unitary (orthogonal for a real matrix), and `s` is real and has the shape of the matrix. Other matrices are decomposed in machine precision.

See:
* [Wikipedia: Singular value decomposition](https://en.wikipedia.org/wiki/Singular_value_decomposition)

### Examples

```
>> SingularValueDecomposition({{1.5, 2.0}, {2.5, 3.0}}) 
{{{0.538954,0.842335},
 {0.842335,-0.538954}},{{4.63555,0.0},
 {0.0,0.107862}},{{0.628678,-0.777666},
 {0.777666,0.628678}}}
```

Symbolic SVD is not implemented, performing numerically.

```
>> SingularValueDecomposition({{3/2, 2}, {5/2, 3}}) 
{{{(47+3*Sqrt(205))/(2*Sqrt(3485+243*Sqrt(205))),(47-3*Sqrt(205))/(2*Sqrt(3485-243*Sqrt(205)))},{(69+5*Sqrt(205))/(2*Sqrt(3485+243*Sqrt(205))),(69-5*Sqrt(205))/(2*Sqrt(3485-243*Sqrt(205)))}},{{Sqrt(43+3*Sqrt(205))/2,0},{0,Sqrt(43-3*Sqrt(205))/2}},{{(-3+Sqrt(205))/(14*Sqrt(1+(3-Sqrt(205))^2/196)),(-3-Sqrt(205))/(14*Sqrt(1+(3+Sqrt(205))^2/196))},{1/Sqrt(1+(3-Sqrt(205))^2/196),1/Sqrt(1+(3+Sqrt(205))^2/196)}}}
```

A matrix of 20-digit numbers keeps its precision:

```
>> SingularValueDecomposition(N({{3,1},{1,3},{0,2}}, 20))
{{{0.59928554706133268714,0.77614128521929610309,-0.19611613513818403192},{0.70512379502946777743,-0.39578603756246247733,0.58834840541455209577},{0.37902145950676766129,-0.49087484947667088377,-0.7844645405527361277}},{{4.2807190190827473492,0},{0,2.3823191808956333331},{0,0}},{{0.58471028466376494325,0.81124218517556085398},{0.81124218517556085398,-0.58471028466376494325}}}
```

Argument {1, {2}} at position 1 is not a non-empty rectangular matrix.

```
>> SingularValueDecomposition({1, {2}})
SingularValueDecomposition({1, {2}})
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SingularValueDecomposition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LinearAlgebra.java#L10439)
