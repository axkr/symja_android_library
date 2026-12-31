## RightTriangleBar

```
RightTriangleBar(x, y, ...)

x ⧐ y
```

> is the infix operator `⧐`, also written `\[RightTriangleBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⧐ y ⧐ z` is the single call `RightTriangleBar(x, y, z)`.

### Examples

```
>> FullForm(a ⧐ b ⧐ c)
RightTriangleBar(a, b, c)

>> RightTriangleBar(a, b)
a⧐b
```
