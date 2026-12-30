## SquareSubset

```
SquareSubset(x, y, ...)

x ⊏ y
```

> is the infix operator `⊏`, also written `\[SquareSubset]`. It has no built-in meaning, so it stays unevaluated.

`x ⊏ y ⊏ z` is the single call `SquareSubset(x, y, z)`.

### Examples

```
>> FullForm(a ⊏ b ⊏ c)
SquareSubset(a, b, c)

>> SquareSubset(a, b)
a⊏b
```
