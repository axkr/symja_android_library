## NotSuperset

```
NotSuperset(x, y, ...)

x ⊅ y
```

> is the infix operator `⊅`, also written `\[NotSuperset]`. It has no built-in meaning, so it stays unevaluated.

`x ⊅ y ⊅ z` is the single call `NotSuperset(x, y, z)`.

### Examples

```
>> FullForm(a ⊅ b ⊅ c)
NotSuperset(a, b, c)

>> NotSuperset(a, b)
a⊅b
```
