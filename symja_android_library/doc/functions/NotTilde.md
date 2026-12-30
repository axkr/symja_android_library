## NotTilde

```
NotTilde(x, y, ...)

x ≁ y
```

> is the infix operator `≁`, also written `\[NotTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ≁ y ≁ z` is the single call `NotTilde(x, y, z)`.

### Examples

```
>> FullForm(a ≁ b ≁ c)
NotTilde(a, b, c)

>> NotTilde(a, b)
a≁b
```
