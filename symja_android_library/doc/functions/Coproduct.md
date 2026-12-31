## Coproduct

```
Coproduct(x, y, ...)

x ∐ y
```

> is the infix operator `∐`, also written `\[Coproduct]`. It has no built-in meaning, so it stays unevaluated.

`x ∐ y ∐ z` is the single call `Coproduct(x, y, z)`.

### Examples

```
>> FullForm(a ∐ b ∐ c)
Coproduct(a, b, c)

>> Coproduct(a, b)
a∐b
```
