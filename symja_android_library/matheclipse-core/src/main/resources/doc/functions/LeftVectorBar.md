## LeftVectorBar

```
LeftVectorBar(x, y, ...)

x ⥒ y
```

> is the infix operator `⥒`, also written `\[LeftVectorBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⥒ y ⥒ z` is the single call `LeftVectorBar(x, y, z)`.

### Examples

```
>> FullForm(a ⥒ b ⥒ c)
LeftVectorBar(a, b, c)

>> LeftVectorBar(a, b)
a⥒b
```
