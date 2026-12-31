## LeftArrowRightArrow

```
LeftArrowRightArrow(x, y, ...)

x ⇆ y
```

> is the infix operator `⇆`, also written `\[LeftArrowRightArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⇆ y ⇆ z` is the single call `LeftArrowRightArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⇆ b ⇆ c)
LeftArrowRightArrow(a, b, c)

>> LeftArrowRightArrow(a, b)
a⇆b
```
