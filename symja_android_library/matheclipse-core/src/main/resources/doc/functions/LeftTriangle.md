## LeftTriangle

```
LeftTriangle(x, y, ...)

x ⊲ y
```

> is the infix operator `⊲`, also written `\[LeftTriangle]`. It has no built-in meaning, so it stays unevaluated.

`x ⊲ y ⊲ z` is the single call `LeftTriangle(x, y, z)`.

### Examples

```
>> FullForm(a ⊲ b ⊲ c)
LeftTriangle(a, b, c)

>> LeftTriangle(a, b)
a⊲b
```
