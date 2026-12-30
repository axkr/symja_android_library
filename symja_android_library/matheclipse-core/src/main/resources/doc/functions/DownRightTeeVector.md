## DownRightTeeVector

```
DownRightTeeVector(x, y, ...)

x ⥟ y
```

> is the infix operator `⥟`, also written `\[DownRightTeeVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⥟ y ⥟ z` is the single call `DownRightTeeVector(x, y, z)`.

### Examples

```
>> FullForm(a ⥟ b ⥟ c)
DownRightTeeVector(a, b, c)

>> DownRightTeeVector(a, b)
a⥟b
```
