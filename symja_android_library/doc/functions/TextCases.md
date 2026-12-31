## TextCases

```
TextCases(text, type)
TextCases(text, type, n)
TextCases(text, {type1, type2, ...})
```

> gives the parts of a text of a type: `"Word"`, `"Sentence"`, `"Number"`, `"EmailAddress"` or `"URL"`; the first `n` of them; or an association of the parts of each type. Numbers are written in digits, with commas between groups of three or hyphens between groups, or in number words. An unknown type gives `{}`.

### Examples

```
>> TextCases("Dial 555-1234; total 1,250.75 euros at -3 degrees, 42 items and three cats.", "Number")
{555-1234,1,250.75,-3,42,three}

>> TextCases("Mail bob@example.org; see https://example.com/a?b=1. Bye.", {"EmailAddress","URL"})
<|EmailAddress->{bob@example.org},URL->{https://example.com/a?b=1}|>
```

### Related terms
[TextWords](TextWords.md), [TextSentences](TextSentences.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of TextCases](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-nlp/src/main/java/org/matheclipse/nlp/builtin/TextFunctions.java#L335)
