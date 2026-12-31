## SquareSubsetEqual

```
SquareSubsetEqual(x, y, ...)

x ⊑ y
```

> is the infix operator `⊑`, also written `\[SquareSubsetEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⊑ y ⊑ z` is the single call `SquareSubsetEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⊑ b ⊑ c)
SquareSubsetEqual(a, b, c)

>> SquareSubsetEqual(a, b)
a⊑b
```
