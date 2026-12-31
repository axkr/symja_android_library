## DownLeftTeeVector

```
DownLeftTeeVector(x, y, ...)

x ⥞ y
```

> is the infix operator `⥞`, also written `\[DownLeftTeeVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⥞ y ⥞ z` is the single call `DownLeftTeeVector(x, y, z)`.

### Examples

```
>> FullForm(a ⥞ b ⥞ c)
DownLeftTeeVector(a, b, c)

>> DownLeftTeeVector(a, b)
a⥞b
```
