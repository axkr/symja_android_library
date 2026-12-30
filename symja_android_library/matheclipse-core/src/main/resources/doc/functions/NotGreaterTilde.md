## NotGreaterTilde

```
NotGreaterTilde(x, y, ...)

x ≵ y
```

> is the infix operator `≵`, also written `\[NotGreaterTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ≵ y ≵ z` is the single call `NotGreaterTilde(x, y, z)`.

### Examples

```
>> FullForm(a ≵ b ≵ c)
NotGreaterTilde(a, b, c)

>> NotGreaterTilde(a, b)
a≵b
```
