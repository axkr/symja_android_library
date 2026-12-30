## NotSupersetEqual

```
NotSupersetEqual(x, y, ...)

x ⊉ y
```

> is the infix operator `⊉`, also written `\[NotSupersetEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⊉ y ⊉ z` is the single call `NotSupersetEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⊉ b ⊉ c)
NotSupersetEqual(a, b, c)

>> NotSupersetEqual(a, b)
a⊉b
```
