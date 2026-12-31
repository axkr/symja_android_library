## LeftDownVector

```
LeftDownVector(x, y, ...)

x ⇃ y
```

> is the infix operator `⇃`, also written `\[LeftDownVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⇃ y ⇃ z` is the single call `LeftDownVector(x, y, z)`.

### Examples

```
>> FullForm(a ⇃ b ⇃ c)
LeftDownVector(a, b, c)

>> LeftDownVector(a, b)
a⇃b
```
