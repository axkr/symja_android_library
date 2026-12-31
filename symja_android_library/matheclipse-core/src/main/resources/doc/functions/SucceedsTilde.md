## SucceedsTilde

```
SucceedsTilde(x, y, ...)

x ≿ y
```

> is the infix operator `≿`, also written `\[SucceedsTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ≿ y ≿ z` is the single call `SucceedsTilde(x, y, z)`.

### Examples

```
>> FullForm(a ≿ b ≿ c)
SucceedsTilde(a, b, c)

>> SucceedsTilde(a, b)
a≿b
```
