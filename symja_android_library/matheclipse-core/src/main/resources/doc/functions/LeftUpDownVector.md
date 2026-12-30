## LeftUpDownVector

```
LeftUpDownVector(x, y, ...)

x ⥑ y
```

> is the infix operator `⥑`, also written `\[LeftUpDownVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⥑ y ⥑ z` is the single call `LeftUpDownVector(x, y, z)`.

### Examples

```
>> FullForm(a ⥑ b ⥑ c)
LeftUpDownVector(a, b, c)

>> LeftUpDownVector(a, b)
a⥑b
```
