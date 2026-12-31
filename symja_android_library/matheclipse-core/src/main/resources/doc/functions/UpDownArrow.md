## UpDownArrow

```
UpDownArrow(x, y, ...)

x ↕ y
```

> is the infix operator `↕`, also written `\[UpDownArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ↕ y ↕ z` is the single call `UpDownArrow(x, y, z)`.

### Examples

```
>> FullForm(a ↕ b ↕ c)
UpDownArrow(a, b, c)

>> UpDownArrow(a, b)
a↕b
```
