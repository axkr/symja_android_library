## LeftTeeVector

```
LeftTeeVector(x, y, ...)

x ⥚ y
```

> is the infix operator `⥚`, also written `\[LeftTeeVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⥚ y ⥚ z` is the single call `LeftTeeVector(x, y, z)`.

### Examples

```
>> FullForm(a ⥚ b ⥚ c)
LeftTeeVector(a, b, c)

>> LeftTeeVector(a, b)
a⥚b
```
