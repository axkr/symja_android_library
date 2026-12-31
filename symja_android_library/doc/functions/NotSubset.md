## NotSubset

```
NotSubset(x, y, ...)

x ⊄ y
```

> is the infix operator `⊄`, also written `\[NotSubset]`. It has no built-in meaning, so it stays unevaluated.

`x ⊄ y ⊄ z` is the single call `NotSubset(x, y, z)`.

### Examples

```
>> FullForm(a ⊄ b ⊄ c)
NotSubset(a, b, c)

>> NotSubset(a, b)
a⊄b
```
