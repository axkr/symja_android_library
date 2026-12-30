## BooleanConvert

```
BooleanConvert(logical-expr)
```

> convert the `logical-expr` to [disjunctive normal form](https://en.wikipedia.org/wiki/Disjunctive_normal_form)

```
BooleanConvert(logical-expr, "CNF")
```

> convert the `logical-expr` to [conjunctive normal form](https://en.wikipedia.org/wiki/Conjunctive_normal_form)

```
BooleanConvert(logical-expr, "DNF")
```

> convert the `logical-expr` to [disjunctive normal form](https://en.wikipedia.org/wiki/Disjunctive_normal_form)

```
BooleanConvert(logical-expr, "ANF")
```

> convert the `logical-expr` to [algebraic normal form](https://en.wikipedia.org/wiki/Algebraic_normal_form)

```
BooleanConvert(logical-expr, "IF")
```

> convert the `logical-expr` to a [binary decision tree](https://en.wikipedia.org/wiki/Binary_decision_diagram) of nested `If` expressions, which test the variables in the order they first appear in `logical-expr`.

```
BooleanConvert(logical-expr, "BDT")
```

> write the decision tree with `And`, `Or` and `Not`: `If(c, a, b)` is `(c && a) || (!c && b)`.

```
BooleanConvert(logical-expr, "IMPLIES")
```

> write the decision tree with `Implies` and `Not` only.

```
BooleanConvert(logical-expr, "BFF")
```

> convert the `logical-expr` to a `BooleanFunction` object applied to the variables of `logical-expr` in the order they first appear.
 
### Examples

```
>> BooleanConvert(Xor(x,y))
(x&&!y)||(!x&&y)

>> BooleanConvert(Xor(x,y), "CNF")
(!x||!y)&&(x||y)

>> BooleanConvert(Xor(x,y), "DNF")
(x&&!y)||(!x&&y)

>> BooleanConvert(x||y, "ANF")
x⊻y⊻x&&y

>> BooleanConvert((x || y) && z, "IF")
If(x,If(z,True,False),If(y,If(z,True,False),False))

>> BooleanConvert((x || y) && z, "BDT")
(x&&z)||(!x&&y&&z)

>> BooleanConvert(x && y, "IMPLIES") // FullForm
Not(Implies(x, Not(y)))
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BooleanConvert](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/BooleanFunctions.java#L1163)
