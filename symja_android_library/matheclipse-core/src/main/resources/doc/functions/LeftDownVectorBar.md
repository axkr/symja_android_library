## LeftDownVectorBar

```
LeftDownVectorBar(x, y, ...)

x ⥙ y
```

> is the infix operator `⥙`, also written `\[LeftDownVectorBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⥙ y ⥙ z` is the single call `LeftDownVectorBar(x, y, z)`.

### Examples

```
>> FullForm(a ⥙ b ⥙ c)
LeftDownVectorBar(a, b, c)

>> LeftDownVectorBar(a, b)
a⥙b
```
