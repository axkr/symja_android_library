## LeftTeeArrow

```
LeftTeeArrow(x, y, ...)

x ↤ y
```

> is the infix operator `↤`, also written `\[LeftTeeArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ↤ y ↤ z` is the single call `LeftTeeArrow(x, y, z)`.

### Examples

```
>> FullForm(a ↤ b ↤ c)
LeftTeeArrow(a, b, c)

>> LeftTeeArrow(a, b)
a↤b
```
