## DiscreteLyapunovSolve

```
DiscreteLyapunovSolve(a, c)
```

> gives the solution `x` of the discrete Lyapunov equation `a.x.ConjugateTranspose(a) - x == c`.

```
DiscreteLyapunovSolve(a, b, c)
```

> gives the solution `x` of `a.x.b - x == c`.

### Examples

```
>> DiscreteLyapunovSolve({{1/3, 0}, {0, 1/4}}, {{2, 0}, {0, 3}})
{{-9/4,0},{0,-16/5}}

>> DiscreteLyapunovSolve({{0, 1}, {-1/3, 0}}, {{1, 1}, {1, 2}})
{{-27/8,-3/4},{-3/4,-19/8}}
```

### Related terms 
[LyapunovSolve](LyapunovSolve.md), [LinearSolve](LinearSolve.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DiscreteLyapunovSolve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixDecompositionFunctions.java#L657)
