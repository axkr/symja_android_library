## DoubleRightArrow

```
DoubleRightArrow(x, y, ...)

x ⇒ y
```

> is the infix operator `⇒`, also written `\[DoubleRightArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⇒ y ⇒ z` is the single call `DoubleRightArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⇒ b ⇒ c)
DoubleRightArrow(a, b, c)

>> DoubleRightArrow(a, b)
a⇒b
```
