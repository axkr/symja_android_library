## PrecedesTilde

```
PrecedesTilde(x, y, ...)

x ≾ y
```

> is the infix operator `≾`, also written `\[PrecedesTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ≾ y ≾ z` is the single call `PrecedesTilde(x, y, z)`.

### Examples

```
>> FullForm(a ≾ b ≾ c)
PrecedesTilde(a, b, c)

>> PrecedesTilde(a, b)
a≾b
```
