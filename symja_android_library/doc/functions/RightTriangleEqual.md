## RightTriangleEqual

```
RightTriangleEqual(x, y, ...)

x ⊵ y
```

> is the infix operator `⊵`, also written `\[RightTriangleEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⊵ y ⊵ z` is the single call `RightTriangleEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⊵ b ⊵ c)
RightTriangleEqual(a, b, c)

>> RightTriangleEqual(a, b)
a⊵b
```
