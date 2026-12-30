## Superset

```
Superset(x, y, ...)

x ⊃ y
```

> is the infix operator `⊃`, also written `\[Superset]`. It has no built-in meaning, so it stays unevaluated.

`x ⊃ y ⊃ z` is the single call `Superset(x, y, z)`.

### Examples

```
>> FullForm(a ⊃ b ⊃ c)
Superset(a, b, c)

>> Superset(a, b)
a⊃b
```
