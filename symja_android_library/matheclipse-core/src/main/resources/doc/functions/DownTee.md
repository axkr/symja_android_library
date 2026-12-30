## DownTee

```
DownTee(x, y, ...)

x ⊤ y
```

> is the infix operator `⊤`, also written `\[DownTee]`. It has no built-in meaning, so it stays unevaluated.

`x ⊤ y ⊤ z` groups to the left: `DownTee(DownTee(x, y), z)`. `⊤` binds less tightly than `⊢` and `⊨`,
and groups left to right together with `⊣`, `⫤` and `⊥`.

### Examples

```
>> FullForm(a ⊤ b ⊤ c)
DownTee(DownTee(a, b), c)

>> FullForm(x ⊥ y ⊤ z)
DownTee(UpTee(x, y), z)

>> DownTee(a, b)
a⊤b
```
