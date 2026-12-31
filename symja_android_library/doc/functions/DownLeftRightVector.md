## DownLeftRightVector

```
DownLeftRightVector(x, y, ...)

x ⥐ y
```

> is the infix operator `⥐`, also written `\[DownLeftRightVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⥐ y ⥐ z` is the single call `DownLeftRightVector(x, y, z)`.

### Examples

```
>> FullForm(a ⥐ b ⥐ c)
DownLeftRightVector(a, b, c)

>> DownLeftRightVector(a, b)
a⥐b
```
