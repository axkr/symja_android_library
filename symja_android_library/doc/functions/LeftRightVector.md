## LeftRightVector

```
LeftRightVector(x, y, ...)

x ⥎ y
```

> is the infix operator `⥎`, also written `\[LeftRightVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⥎ y ⥎ z` is the single call `LeftRightVector(x, y, z)`.

### Examples

```
>> FullForm(a ⥎ b ⥎ c)
LeftRightVector(a, b, c)

>> LeftRightVector(a, b)
a⥎b
```
