## LeftUpVectorBar

```
LeftUpVectorBar(x, y, ...)

x ⥘ y
```

> is the infix operator `⥘`, also written `\[LeftUpVectorBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⥘ y ⥘ z` is the single call `LeftUpVectorBar(x, y, z)`.

### Examples

```
>> FullForm(a ⥘ b ⥘ c)
LeftUpVectorBar(a, b, c)

>> LeftUpVectorBar(a, b)
a⥘b
```
