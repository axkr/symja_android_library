## DoubleDownArrow

```
DoubleDownArrow(x, y, ...)

x ⇓ y
```

> is the infix operator `⇓`, also written `\[DoubleDownArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⇓ y ⇓ z` is the single call `DoubleDownArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⇓ b ⇓ c)
DoubleDownArrow(a, b, c)

>> DoubleDownArrow(a, b)
a⇓b
```
