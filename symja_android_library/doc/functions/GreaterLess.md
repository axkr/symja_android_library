## GreaterLess

```
GreaterLess(x, y, ...)

x ≷ y
```

> is the infix operator `≷`, also written `\[GreaterLess]`. It has no built-in meaning, so it stays unevaluated.

`x ≷ y ≷ z` is the single call `GreaterLess(x, y, z)`.

### Examples

```
>> FullForm(a ≷ b ≷ c)
GreaterLess(a, b, c)

>> GreaterLess(a, b)
a≷b
```
