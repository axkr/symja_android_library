## LeftRightArrow

```
LeftRightArrow(x, y, ...)

x ↔ y
```

> is the infix operator `↔`, also written `\[LeftRightArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ↔ y ↔ z` is the single call `LeftRightArrow(x, y, z)`.

### Examples

```
>> FullForm(a ↔ b ↔ c)
LeftRightArrow(a, b, c)

>> LeftRightArrow(a, b)
a↔b
```
