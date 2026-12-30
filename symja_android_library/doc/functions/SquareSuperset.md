## SquareSuperset

```
SquareSuperset(x, y, ...)

x ⊐ y
```

> is the infix operator `⊐`, also written `\[SquareSuperset]`. It has no built-in meaning, so it stays unevaluated.

`x ⊐ y ⊐ z` is the single call `SquareSuperset(x, y, z)`.

### Examples

```
>> FullForm(a ⊐ b ⊐ c)
SquareSuperset(a, b, c)

>> SquareSuperset(a, b)
a⊐b
```
