## Conjunction

```
Conjunction(expr, {x1, x2, ...})
```

> is the `And` of an expression over all True/False assignments of the given variables `x1, x2, ...`.

```
Conjunction(expr, x)
```

> does this for one variable `x`.

The result is minimized with `BooleanMinimize`. `Conjunction(expr, x)` is the universal quantifier `ForAll(x, expr)` over the Booleans.

### Examples

```
>> Conjunction(p || q, q)
p

>> Conjunction((p || q) && (!p || r), {p})
q&&r

>> Conjunction(p && q, {p, q})
False
```

### Related terms 
[Disjunction](Disjunction.md), [BooleanMinimize](BooleanMinimize.md), [And](And.md), `ForAll`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Conjunction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AlgebraLogicFunctions.java#L567)
