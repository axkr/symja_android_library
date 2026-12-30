## ExcludedForms

```
Simplify(expr, ExcludedForms -> {pattern1, pattern2, ...})
```

> is an option of `Simplify` and `FullSimplify`: subexpressions that match one of the patterns are not simplified.

Every matching subexpression is replaced by a unique symbol, the expression is simplified, and the subexpressions are put back. The default is `ExcludedForms -> {}`.

`ExcludedForms` has no evaluation of its own.

### Examples

```
>> Simplify(Sqrt(x^2) + Sqrt(y^2), x > 0 && y > 0)
x+y

>> Simplify(Sqrt(x^2) + Sqrt(y^2), x > 0 && y > 0, ExcludedForms -> Sqrt(y^2))
x+Sqrt(y^2)

>> Simplify((x^2 - 1)/(x - 1) + Sqrt(y^2), ExcludedForms -> Sqrt(_))
1+x+Sqrt(y^2)
```

### Related terms 
[Simplify](Simplify.md), [FullSimplify](FullSimplify.md)
