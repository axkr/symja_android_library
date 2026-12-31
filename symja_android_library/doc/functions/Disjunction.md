## Disjunction

```
Disjunction(expr, {x1, x2, ...})
```

> is the `Or` of an expression over all True/False assignments of the given variables `x1, x2, ...`.

```
Disjunction(expr, x)
```

> does this for one variable `x`.

The result is minimized with `BooleanMinimize`. `Disjunction(expr, x)` is the existential quantifier `Exists(x, expr)` over the Booleans.

### Examples

```
>> Disjunction(p && q, q)
p

>> Disjunction(Xor(p, q, r), {q, r})
True

>> Disjunction(Implies(p, q), {p, q})
True
```

### Related terms 
[Conjunction](Conjunction.md), [BooleanMinimize](BooleanMinimize.md), [Or](Or.md), `Exists`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Disjunction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AlgebraLogicFunctions.java#L567)
