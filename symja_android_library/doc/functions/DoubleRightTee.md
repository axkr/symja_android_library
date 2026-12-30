## DoubleRightTee

```
DoubleRightTee(x, y, ...)

x ⊨ y
```

> is the infix operator `⊨`, also written `\[DoubleRightTee]`. It has no built-in meaning, so it stays unevaluated.

`x ⊨ y ⊨ z` groups to the right: `DoubleRightTee(x, DoubleRightTee(y, z))`.

### Examples

```
>> FullForm(a ⊨ b ⊨ c)
DoubleRightTee(a, DoubleRightTee(b, c))

>> DoubleRightTee(a, b)
a⊨b
```
