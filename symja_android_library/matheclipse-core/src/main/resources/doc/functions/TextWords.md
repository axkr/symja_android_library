## TextWords

```
TextWords(text)
TextWords(text, n)
```

> gives the words of a text, or the first `n` of them. A word is a run of characters between white space without the characters at its ends that are neither letters nor digits, so inner hyphens and apostrophes stay.

### Examples

```
>> TextWords("The quick-witted fox doesn't jump; it leaps over 3.5 fences!")
{The,quick-witted,fox,doesn't,jump,it,leaps,over,3.5,fences}
```

### Related terms
[TextSentences](TextSentences.md), [TextCases](TextCases.md), [WordCount](WordCount.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of TextWords](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-nlp/src/main/java/org/matheclipse/nlp/builtin/TextFunctions.java#L229)
