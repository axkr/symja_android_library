## SchurDecomposition

```
SchurDecomposition(matrix)
```

> calculate the Schur-decomposition as a list `{q, t}` of a square numeric `matrix`, such that `matrix == q.t.ConjugateTranspose(q)`. For a real matrix `t` is real and block upper triangular; for a complex matrix `q` is unitary and `t` is upper triangular with the eigenvalues on its diagonal.

The matrix must have inexact entries. A matrix of arbitrary-precision numbers is decomposed in the least precision of its entries (Hessenberg reduction followed by the Francis double-shift QR iteration for a real matrix and the single-shift QR iteration for a complex matrix); other matrices are decomposed in machine precision.

See:    
* [Wikipedia - Schur decomposition](https://en.wikipedia.org/wiki/Schur_decomposition) 
 
### Examples

```
>> {q,t} = SchurDecomposition({{1.0, 2.0*I},{-2.0*I, 1.0}})
{
{{0.707107,I*(-0.707107)},
 {I*(-0.707107),0.707107}},
{{3.0,0.0},
 {0.0,-1.0}}}

>> {q,t} = SchurDecomposition({{1.0,2.0},{3.0,4.0}})
{
{{-0.824565,-0.565767},
 {0.565767,-0.824565}},
{{-0.372281,-1.0},
 {0.0,5.37228}}}
```

A matrix of 20-digit numbers keeps its precision:

```
>> {q,t} = SchurDecomposition(N({{2,-1,0},{1,3,1},{0,2,1}}, 20))
{{{-0.7132750814831061298,0.62908437853974884971,0.3090169943749474241},{0.44082824368491034498,0.74543306847072279756,-0.5},{0.54489367559639156963,0.22041412184245517249,0.8090169943749474241}},{{2.6180339887498948482,1.9270509831248422723,-1.0699126222246591947},{0,3,0.37651226970967700946},{0,0,0.3819660112501051518}}}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SchurDecomposition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LinearAlgebra.java#L10336)
