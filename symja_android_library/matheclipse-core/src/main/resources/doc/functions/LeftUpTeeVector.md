## LeftUpTeeVector

```
LeftUpTeeVector(x, y, ...)

x ⥠ y
```

> is the infix operator `⥠`, also written `\[LeftUpTeeVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⥠ y ⥠ z` is the single call `LeftUpTeeVector(x, y, z)`.

### Examples

```
>> FullForm(a ⥠ b ⥠ c)
LeftUpTeeVector(a, b, c)

>> LeftUpTeeVector(a, b)
a⥠b
```
