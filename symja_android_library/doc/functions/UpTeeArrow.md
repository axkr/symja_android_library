## UpTeeArrow

```
UpTeeArrow(x, y, ...)

x ↥ y
```

> is the infix operator `↥`, also written `\[UpTeeArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ↥ y ↥ z` is the single call `UpTeeArrow(x, y, z)`.

### Examples

```
>> FullForm(a ↥ b ↥ c)
UpTeeArrow(a, b, c)

>> UpTeeArrow(a, b)
a↥b
```
