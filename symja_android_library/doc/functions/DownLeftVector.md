## DownLeftVector

```
DownLeftVector(x, y, ...)

x ↽ y
```

> is the infix operator `↽`, also written `\[DownLeftVector]`. It has no built-in meaning, so it stays unevaluated.

`x ↽ y ↽ z` is the single call `DownLeftVector(x, y, z)`.

### Examples

```
>> FullForm(a ↽ b ↽ c)
DownLeftVector(a, b, c)

>> DownLeftVector(a, b)
a↽b
```
