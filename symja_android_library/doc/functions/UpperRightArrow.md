## UpperRightArrow

```
UpperRightArrow(x, y, ...)

x ↗ y
```

> is the infix operator `↗`, also written `\[UpperRightArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ↗ y ↗ z` is the single call `UpperRightArrow(x, y, z)`.

### Examples

```
>> FullForm(a ↗ b ↗ c)
UpperRightArrow(a, b, c)

>> UpperRightArrow(a, b)
a↗b
```
