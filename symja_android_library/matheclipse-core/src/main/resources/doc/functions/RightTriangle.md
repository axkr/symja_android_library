## RightTriangle

```
RightTriangle(x, y, ...)

x ⊳ y
```

> is the infix operator `⊳`, also written `\[RightTriangle]`. It has no built-in meaning, so it stays unevaluated.

`x ⊳ y ⊳ z` is the single call `RightTriangle(x, y, z)`.

### Examples

```
>> FullForm(a ⊳ b ⊳ c)
RightTriangle(a, b, c)

>> RightTriangle(a, b)
a⊳b
```
