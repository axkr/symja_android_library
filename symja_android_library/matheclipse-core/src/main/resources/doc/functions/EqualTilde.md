## EqualTilde

```
EqualTilde(x, y, ...)

x ≂ y
```

> is the infix operator `≂`, also written `\[EqualTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ≂ y ≂ z` is the single call `EqualTilde(x, y, z)`.

### Examples

```
>> FullForm(a ≂ b ≂ c)
EqualTilde(a, b, c)

>> EqualTilde(a, b)
a≂b
```
