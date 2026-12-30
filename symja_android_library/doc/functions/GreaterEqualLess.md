## GreaterEqualLess

```
GreaterEqualLess(x, y, ...)

x ⋛ y
```

> is the infix operator `⋛`, also written `\[GreaterEqualLess]`. It has no built-in meaning, so it stays unevaluated.

`x ⋛ y ⋛ z` is the single call `GreaterEqualLess(x, y, z)`.

### Examples

```
>> FullForm(a ⋛ b ⋛ c)
GreaterEqualLess(a, b, c)

>> GreaterEqualLess(a, b)
a⋛b
```
