## GreaterTilde

```
GreaterTilde(x, y, ...)

x ≳ y
```

> is the infix operator `≳`, also written `\[GreaterTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ≳ y ≳ z` is the single call `GreaterTilde(x, y, z)`.

### Examples

```
>> FullForm(a ≳ b ≳ c)
GreaterTilde(a, b, c)

>> GreaterTilde(a, b)
a≳b
```
