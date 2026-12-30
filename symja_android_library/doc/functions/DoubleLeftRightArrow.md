## DoubleLeftRightArrow

```
DoubleLeftRightArrow(x, y, ...)

x ⇔ y
```

> is the infix operator `⇔`, also written `\[DoubleLeftRightArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⇔ y ⇔ z` is the single call `DoubleLeftRightArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⇔ b ⇔ c)
DoubleLeftRightArrow(a, b, c)

>> DoubleLeftRightArrow(a, b)
a⇔b
```
