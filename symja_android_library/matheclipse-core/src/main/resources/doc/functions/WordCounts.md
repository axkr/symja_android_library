## WordCounts

```
WordCounts(text)
WordCounts(text, n)
```

> gives an association of the words of a text and how often each occurs, the most frequent first and of equally frequent words the one that occurs last first; with `n` of the sequences of `n` consecutive words, keyed by the list of the words. `IgnoreCase -> True` counts the words in lower case.

### Examples

```
>> WordCounts("red fish blue fish one fish two fish red")
<|fish->4,red->2,two->1,one->1,blue->1|>

>> WordCounts("a b a b a", 2)
<|{b,a}->2,{a,b}->2|>
```

### Related terms
[WordCount](WordCount.md), [WordFrequency](WordFrequency.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of WordCounts](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-nlp/src/main/java/org/matheclipse/nlp/builtin/TextFunctions.java#L404)
