## CupCap

```
CupCap(x, y, ...)

x ≍ y
```

> is the infix operator `≍`, also written `\[CupCap]`. It has no built-in meaning, so it stays unevaluated.

`x ≍ y ≍ z` is the single call `CupCap(x, y, z)`.

### Examples

```
>> FullForm(a ≍ b ≍ c)
CupCap(a, b, c)

>> CupCap(a, b)
a≍b
```
