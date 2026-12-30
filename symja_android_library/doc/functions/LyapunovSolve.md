## LyapunovSolve

```
LyapunovSolve(a, c)
```

> gives the solution `x` of the continuous Lyapunov equation `a.x + x.ConjugateTranspose(a) == c`.

```
LyapunovSolve(a, b, c)
```

> gives the solution `x` of the Sylvester equation `a.x + x.b == c`.

The equation is solved exactly as a linear system for the columns of `x`. If the solution isn't unique, a particular solution is given; if there is none, the message `nosol` is printed and the call stays unevaluated.

### Examples

```
>> LyapunovSolve({{2, 1}, {0, 4}}, {{3, 0}, {0, 2}})
{{37/48,-1/24},{-1/24,1/4}}

>> LyapunovSolve({{1, 0}, {0, 2}}, {{3, 1}, {0, 5}}, {{1, 1}, {1, 1}})
{{1/4,1/8},{1/5,4/35}}
```

### Related terms 
[DiscreteLyapunovSolve](DiscreteLyapunovSolve.md), [LinearSolve](LinearSolve.md), [KroneckerProduct](KroneckerProduct.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LyapunovSolve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixDecompositionFunctions.java#L657)
