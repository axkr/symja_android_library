## Subset

```
Subset(x, y, ...)

x ⊂ y
```

> is the infix operator `⊂`, also written `\[Subset]`. It has no built-in meaning, so it stays unevaluated.

`x ⊂ y ⊂ z` is the single call `Subset(x, y, z)`.

### Examples

```
>> FullForm(a ⊂ b ⊂ c)
Subset(a, b, c)

>> Subset(a, b)
a⊂b
```
