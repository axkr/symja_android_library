## AsymptoticSolve

```
AsymptoticSolve(equation, v->b, {x,a,order})
```

> returns an asymptotic approximation for the `equation` to order `order`.

### Examples

```
>> AsymptoticSolve(y^2 + y - 2 - x == 0, y -> 1, {x, 0, 2}) 
{{y->1+x/3-x^2/27}}
```

Without a base point `b`, all solutions are expanded, including those which diverge at the expansion point. For these, `order` counts from the leading power of `x-a`:

```
>> AsymptoticSolve(x*y^2 + y - 2 == 0, y, {x, 0, 1})
{{y->2-4*x},{y->-1/x}}
```

Solutions which start in a multiple root are series in fractional powers:

```
>> AsymptoticSolve(y^5 - y^2 + x == 0, y -> 0, {x, 0, 2})
{{y->-Sqrt(x)+x^2/2},{y->Sqrt(x)+x^2/2}}
```

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of AsymptoticSolve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/AsymptoticSolve.java#L38)
