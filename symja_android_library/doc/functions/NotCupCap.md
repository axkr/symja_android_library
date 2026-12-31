## NotCupCap

```
NotCupCap(x, y, ...)

x ≭ y
```

> is the infix operator `≭`, also written `\[NotCupCap]`. It has no built-in meaning, so it stays unevaluated.

`x ≭ y ≭ z` is the single call `NotCupCap(x, y, z)`.

### Examples

```
>> FullForm(a ≭ b ≭ c)
NotCupCap(a, b, c)

>> NotCupCap(a, b)
a≭b
```
