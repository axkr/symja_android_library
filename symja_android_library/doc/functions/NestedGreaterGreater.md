## NestedGreaterGreater

```
NestedGreaterGreater(x, y, ...)

x ⪢ y
```

> is the infix operator `⪢`, also written `\[NestedGreaterGreater]`. It has no built-in meaning, so it stays unevaluated.

`x ⪢ y ⪢ z` is the single call `NestedGreaterGreater(x, y, z)`.

### Examples

```
>> FullForm(a ⪢ b ⪢ c)
NestedGreaterGreater(a, b, c)

>> NestedGreaterGreater(a, b)
a⪢b
```
