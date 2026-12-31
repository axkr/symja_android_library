## LeftTriangleEqual

```
LeftTriangleEqual(x, y, ...)

x ⊴ y
```

> is the infix operator `⊴`, also written `\[LeftTriangleEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⊴ y ⊴ z` is the single call `LeftTriangleEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⊴ b ⊴ c)
LeftTriangleEqual(a, b, c)

>> LeftTriangleEqual(a, b)
a⊴b
```
