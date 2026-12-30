## LeftDownTeeVector

```
LeftDownTeeVector(x, y, ...)

x ⥡ y
```

> is the infix operator `⥡`, also written `\[LeftDownTeeVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⥡ y ⥡ z` is the single call `LeftDownTeeVector(x, y, z)`.

### Examples

```
>> FullForm(a ⥡ b ⥡ c)
LeftDownTeeVector(a, b, c)

>> LeftDownTeeVector(a, b)
a⥡b
```
