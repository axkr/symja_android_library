## NotLeftTriangleEqual

```
NotLeftTriangleEqual(x, y, ...)

x ⋬ y
```

> is the infix operator `⋬`, also written `\[NotLeftTriangleEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⋬ y ⋬ z` is the single call `NotLeftTriangleEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⋬ b ⋬ c)
NotLeftTriangleEqual(a, b, c)

>> NotLeftTriangleEqual(a, b)
a⋬b
```
