## UpArrowBar

```
UpArrowBar(x, y, ...)

x ⤒ y
```

> is the infix operator `⤒`, also written `\[UpArrowBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⤒ y ⤒ z` is the single call `UpArrowBar(x, y, z)`.

### Examples

```
>> FullForm(a ⤒ b ⤒ c)
UpArrowBar(a, b, c)

>> UpArrowBar(a, b)
a⤒b
```
