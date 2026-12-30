## ImageSizeAction

```
ImageSizeAction
```

> is an option of `Pane` and similar wrappers. It controls how the contents are fitted if they need more or less space than `ImageSize` allows.

Symja recognises `ImageSizeAction` as a built-in `System` symbol, so a package or a front end that writes it - the WLJS notebook's graphics code does - refers to that symbol rather than creating one in its own context. Symja does not act on it.

The WLJS notebook also reads it as an option of `Graphics`.

### Implementation status

* &#x1F9EA; - experimental
