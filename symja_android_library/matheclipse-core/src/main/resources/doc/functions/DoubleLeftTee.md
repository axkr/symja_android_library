## DoubleLeftTee

```
DoubleLeftTee(x, y, ...)

x ⫤ y
```

> is the infix operator `⫤`, also written `\[DoubleLeftTee]`. It has no built-in meaning, so it stays unevaluated.

`x ⫤ y ⫤ z` groups to the left: `DoubleLeftTee(DoubleLeftTee(x, y), z)`. It binds less tightly than `⊢` and `⊨`, and groups left to right together with `⊣`, `⫤`, `⊤` and `⊥`.

### Examples

```
>> FullForm(a ⫤ b ⫤ c)
DoubleLeftTee(DoubleLeftTee(a, b), c)

>> FullForm(x ⊤ y ⫤ z)
DoubleLeftTee(DownTee(x, y), z)

>> DoubleLeftTee(a, b)
a⫤b
```
