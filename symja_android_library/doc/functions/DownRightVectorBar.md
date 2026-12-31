## DownRightVectorBar

```
DownRightVectorBar(x, y, ...)

x ⥗ y
```

> is the infix operator `⥗`, also written `\[DownRightVectorBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⥗ y ⥗ z` is the single call `DownRightVectorBar(x, y, z)`.

### Examples

```
>> FullForm(a ⥗ b ⥗ c)
DownRightVectorBar(a, b, c)

>> DownRightVectorBar(a, b)
a⥗b
```
