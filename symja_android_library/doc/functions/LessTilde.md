## LessTilde

```
LessTilde(x, y, ...)

x ≲ y
```

> is the infix operator `≲`, also written `\[LessTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ≲ y ≲ z` is the single call `LessTilde(x, y, z)`.

### Examples

```
>> FullForm(a ≲ b ≲ c)
LessTilde(a, b, c)

>> LessTilde(a, b)
a≲b
```
