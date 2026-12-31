## DownLeftVectorBar

```
DownLeftVectorBar(x, y, ...)

x ⥖ y
```

> is the infix operator `⥖`, also written `\[DownLeftVectorBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⥖ y ⥖ z` is the single call `DownLeftVectorBar(x, y, z)`.

### Examples

```
>> FullForm(a ⥖ b ⥖ c)
DownLeftVectorBar(a, b, c)

>> DownLeftVectorBar(a, b)
a⥖b
```
