## OperatorApplied

```
OperatorApplied(f)[x][y]
```

> gives `f(y, x)`.

```
OperatorApplied(f, n)[x1]...[xn]
```

> gives `f(x1, ..., xn)` once all `n` arguments are given.

```
OperatorApplied(f, {i1, ..., in})[x1]...[xn]
```

> gives `f(x_i1, ..., x_in)`.

### Examples

```
>> OperatorApplied(Subtract)[3][20]
17

>> OperatorApplied(g, {3, 1, 2})[p][q][r]
g(r,p,q)
```

### Related terms 
[CurryApplied](CurryApplied.md), `Curry`, `ReverseApplied`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of OperatorApplied](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L2544)
