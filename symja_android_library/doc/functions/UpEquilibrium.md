## UpEquilibrium

```
UpEquilibrium(x, y, ...)

x ⥮ y
```

> is the infix operator `⥮`, also written `\[UpEquilibrium]`. It has no built-in meaning, so it stays unevaluated.

`x ⥮ y ⥮ z` is the single call `UpEquilibrium(x, y, z)`.

### Examples

```
>> FullForm(a ⥮ b ⥮ c)
UpEquilibrium(a, b, c)

>> UpEquilibrium(a, b)
a⥮b
```
