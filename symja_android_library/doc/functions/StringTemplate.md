## StringTemplate

```
StringTemplate(string)
```

> gives a `TemplateObject` for the text `string`. The slots are `` `name` ``, `` `1` `` or two backquotes for the next position; `<* expr *>` is replaced by the value of an expression.

```
StringTemplate(string, InsertionFunction->f, CombinerFunction->g)
```

> writes the values with `f` instead of `TextString` and joins the parts with `g` instead of `StringJoin`.
	 

### Examples

```
>> StringTemplate("The quick brown `a` jumps over the lazy `b`.")[<|"a" -> "fox", "b" -> "dog"|>]
The quick brown fox jumps over the lazy dog.

>> TemplateApply(StringTemplate("The quick brown `a` jumps over the lazy `b`."),<|"a" -> "fox", "b" -> "dog"|>)
The quick brown fox jumps over the lazy dog.
```

```
>> TemplateApply("2^10 is <* 2^10 *>.")
2^10 is 1024.
```

### Related terms 
[TemplateApply](TemplateApply.md),[TemplateIf](TemplateIf.md), [TemplateSlot](TemplateSlot.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of StringTemplate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringFunctions.java#L4556)
