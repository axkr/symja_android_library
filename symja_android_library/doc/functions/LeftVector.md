## LeftVector

```
LeftVector(x, y, ...)

x ↼ y
```

> is the infix operator `↼`, also written `\[LeftVector]`. It has no built-in meaning, so it stays unevaluated.

`x ↼ y ↼ z` is the single call `LeftVector(x, y, z)`.

### Examples

```
>> FullForm(a ↼ b ↼ c)
LeftVector(a, b, c)

>> LeftVector(a, b)
a↼b
```
