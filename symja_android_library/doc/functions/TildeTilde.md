## TildeTilde

```
TildeTilde(x, y, ...)

x ≈ y
```

> is the infix operator `≈`, also written `\[TildeTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ≈ y ≈ z` is the single call `TildeTilde(x, y, z)`.

### Examples

```
>> FullForm(a ≈ b ≈ c)
TildeTilde(a, b, c)

>> TildeTilde(a, b)
a≈b
```
