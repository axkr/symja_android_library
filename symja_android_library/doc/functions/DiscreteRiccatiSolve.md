## DiscreteRiccatiSolve

```
DiscreteRiccatiSolve({a, b}, {q, r})
```

> gives the stabilizing solution `x` of the discrete-time algebraic Riccati equation `Transpose(a).x.a - x - Transpose(a).x.b.Inverse(r + Transpose(b).x.b).Transpose(b).x.a + q == 0` of the system with the state matrix `a` and the input matrix `b`, the state weight `q` and the input weight `r`.

```
DiscreteRiccatiSolve({a, b}, {q, r, p})
```

> includes the cross weight `p` between states and inputs: `Transpose(a).x.a - x - (Transpose(a).x.b + p).Inverse(r + Transpose(b).x.b).(Transpose(b).x.a + Transpose(p)) + q == 0`.

The solution is stabilizing if all the eigenvalues of the closed loop matrix `a - b.k` with the gain `k = Inverse(r + Transpose(b).x.b).(Transpose(b).x.a + Transpose(p))` lie inside the unit circle. The matrices must be numeric; they may be complex, then `ConjugateTranspose` takes the place of `Transpose`. Neither `a` nor `r` needs to be invertible.

* Matrices with a machine number give the solution in machine precision.
* Matrices with arbitrary-precision numbers give it in their least precision, for up to 8 states.
* Exact matrices of a single state and a single input give the exact solution; larger exact systems stay unevaluated.

The message `DiscreteRiccatiSolve::nosol` says that there is no stabilizing solution, `DiscreteRiccatiSolve::ncsol` that no stabilizing solution could be computed, for example because closed loop eigenvalues lie on the unit circle.

```
DiscreteRiccatiSolve({a, b}, {q, r}, Method -> Automatic)
```

> the only option value is `Automatic`.

See
* [Wikipedia - Algebraic Riccati equation](https://en.wikipedia.org/wiki/Algebraic_Riccati_equation)

### Examples

```
>> a = {{1.2, 0.5}, {0, 0.8}}; b = {{0}, {1}}; q = IdentityMatrix(2); r = {{2}};

>> x = DiscreteRiccatiSolve({a, b}, {q, r})
{{8.83723,4.66322},
 {4.66322,4.40575}}
```

The solution satisfies the equation:

```
>> Chop(Transpose(a).x.a - x - Transpose(a).x.b.Inverse(r + Transpose(b).x.b).Transpose(b).x.a + q)
{{0,0},{0,0}}
```

With a cross weight:

```
>> DiscreteRiccatiSolve({a, b}, {q, r, {{0.5}, {0}}})
{{7.75623,3.94106},
 {3.94106,4.1969}}
```

An unstable mode which the input doesn't reach can't be stabilized:

```
>> DiscreteRiccatiSolve({{{1.5}}, {{0.0}}}, {{{1.0}}, {{1.0}}})
DiscreteRiccatiSolve({{{1.5}},{{0.0}}},{{{1.0}},{{1.0}}})
```

The exact solution of a single state:

```
>> DiscreteRiccatiSolve({{{3}}, {{1}}}, {{{2}}, {{1}}})
{{5+3*Sqrt(3)}}
```

An arbitrary-precision number gives the solution in its precision:

```
>> DiscreteRiccatiSolve({{{3`30}}, {{1}}}, {{{2}}, {{1}}})
{{10.1961524227066318805823390245}}
```

Larger exact systems stay unevaluated, `N` gives the numeric solution:

```
>> N(DiscreteRiccatiSolve({{{1, 1}, {0, 1}}, {{0}, {1}}}, {{{1, 0}, {0, 1}}, {{1}}}))
{{2.94712,2.36921},
 {2.36921,4.61313}}
```

### Related terms
[RiccatiSolve](RiccatiSolve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DiscreteRiccatiSolve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/DiscreteRiccatiSolve.java#L51)
