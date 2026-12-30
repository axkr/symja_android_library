## SucceedsEqual

```
SucceedsEqual(x, y, ...)

x ⪰ y
```

> is the infix operator `⪰`, also written `\[SucceedsEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⪰ y ⪰ z` is the single call `SucceedsEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⪰ b ⪰ c)
SucceedsEqual(a, b, c)

>> SucceedsEqual(a, b)
a⪰b
```
