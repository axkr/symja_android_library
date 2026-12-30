## DownTeeArrow

```
DownTeeArrow(x, y, ...)

x ↧ y
```

> is the infix operator `↧`, also written `\[DownTeeArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ↧ y ↧ z` is the single call `DownTeeArrow(x, y, z)`.

### Examples

```
>> FullForm(a ↧ b ↧ c)
DownTeeArrow(a, b, c)

>> DownTeeArrow(a, b)
a↧b
```
