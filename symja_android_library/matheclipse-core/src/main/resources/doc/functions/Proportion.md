## Proportion

```
Proportion(x, y, ...)

x ∷ y
```

> is the infix operator `∷`, also written `\[Proportion]`. It has no built-in meaning, so it stays unevaluated.

`x ∷ y ∷ z` is the single call `Proportion(x, y, z)`.

### Examples

```
>> FullForm(a ∷ b ∷ c)
Proportion(a, b, c)

>> Proportion(a, b)
a∷b
```
