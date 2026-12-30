## LeftTriangleBar

```
LeftTriangleBar(x, y, ...)

x ⧏ y
```

> is the infix operator `⧏`, also written `\[LeftTriangleBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⧏ y ⧏ z` is the single call `LeftTriangleBar(x, y, z)`.

### Examples

```
>> FullForm(a ⧏ b ⧏ c)
LeftTriangleBar(a, b, c)

>> LeftTriangleBar(a, b)
a⧏b
```
