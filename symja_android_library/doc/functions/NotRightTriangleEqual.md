## NotRightTriangleEqual

```
NotRightTriangleEqual(x, y, ...)

x ⋭ y
```

> is the infix operator `⋭`, also written `\[NotRightTriangleEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⋭ y ⋭ z` is the single call `NotRightTriangleEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⋭ b ⋭ c)
NotRightTriangleEqual(a, b, c)

>> NotRightTriangleEqual(a, b)
a⋭b
```
