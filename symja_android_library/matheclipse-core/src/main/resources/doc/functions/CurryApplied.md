## CurryApplied

```
CurryApplied(f, n)[x1]...[xn]
```

> gives `f(x1, ..., xn)` once all `n` arguments are given.

```
CurryApplied(f, {i1, ..., in})[x1]...[xn]
```

> gives `f(x_i1, ..., x_in)`.

```
CurryApplied(n)[f]
```

> is `CurryApplied(f, n)`.

### Examples

```
>> CurryApplied(Times, 3)[2][5][7]
70

>> CurryApplied(2)[g][p][q]
g(p,q)
```

### Related terms 
[OperatorApplied](OperatorApplied.md), `Curry`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CurryApplied](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L2544)
