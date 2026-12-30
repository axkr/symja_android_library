## TextSentences

```
TextSentences(text)
TextSentences(text, n)
```

> gives the sentences of a text, or the first `n - 1` sentences and the rest of the text. A sentence ends after `.`, `?`, `!` or `…` and the closing quotes and brackets after it, when white space and then no lower case letter follow, and at an empty line. It does not end after a title like `Mr.` or `Dr.`, after an initial, or at a single line break.

### Examples

```
>> TextSentences("He met Dr. Brown at 5.30 p.m. on Monday. Was he late? No! He waited... then left.")
{He met Dr. Brown at 5.30 p.m. on Monday.,Was he late?,No!,He waited... then left.}

>> TextSentences("One. Two. Three.", 2)
{One.,Two. Three.}
```

### Related terms
[TextWords](TextWords.md), [TextCases](TextCases.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of TextSentences](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-nlp/src/main/java/org/matheclipse/nlp/builtin/TextFunctions.java#L252)
