## NotRightTriangle

```
NotRightTriangle(x, y, ...)

x ⋫ y
```

> is the infix operator `⋫`, also written `\[NotRightTriangle]`. It has no built-in meaning, so it stays unevaluated.

`x ⋫ y ⋫ z` is the single call `NotRightTriangle(x, y, z)`.

### Examples

```
>> FullForm(a ⋫ b ⋫ c)
NotRightTriangle(a, b, c)

>> NotRightTriangle(a, b)
a⋫b
```
