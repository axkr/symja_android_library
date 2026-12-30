## NotTildeTilde

```
NotTildeTilde(x, y, ...)

x ≉ y
```

> is the infix operator `≉`, also written `\[NotTildeTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ≉ y ≉ z` is the single call `NotTildeTilde(x, y, z)`.

### Examples

```
>> FullForm(a ≉ b ≉ c)
NotTildeTilde(a, b, c)

>> NotTildeTilde(a, b)
a≉b
```
