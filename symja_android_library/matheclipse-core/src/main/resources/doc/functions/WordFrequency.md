## WordFrequency

```
WordFrequency(text, word)
WordFrequency(text, {word1, word2, ...})
```

> gives the fraction of the words of a text that are `word`, or an association of the fractions. `IgnoreCase -> True` compares in lower case.

### Examples

```
>> WordFrequency("red fish blue fish one fish", "fish")
0.5

>> WordFrequency("Red fish red", {"red","blue"}, IgnoreCase->True)
<|red->0.666667,blue->0.0|>
```

### Related terms
[WordCounts](WordCounts.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of WordFrequency](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-nlp/src/main/java/org/matheclipse/nlp/builtin/TextFunctions.java#L461)
