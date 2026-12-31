## SquareSupersetEqual

```
SquareSupersetEqual(x, y, ...)

x ⊒ y
```

> is the infix operator `⊒`, also written `\[SquareSupersetEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⊒ y ⊒ z` is the single call `SquareSupersetEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⊒ b ⊒ c)
SquareSupersetEqual(a, b, c)

>> SquareSupersetEqual(a, b)
a⊒b
```
