## DeleteStopwords

```
DeleteStopwords(text)
DeleteStopwords({word1, word2, ...})
```

> deletes the English stopwords (digits, articles, pronouns, prepositions, conjunctions, common adverbs, forms of the auxiliary and modal verbs) from a text, keeping the white space and the punctuation between the words, or from a list of words. Case does not matter. In a text the straight apostrophe belongs to a word (`wasn't`), the typographic one `’` separates words.

### Examples

```
>> DeleteStopwords("The cat sat on the mat, and it wasn't happy.")
 cat sat   mat,    happy.

>> DeleteStopwords({"The","cat","is","here"})
{cat}
```

### Related terms
[TextWords](TextWords.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DeleteStopwords](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-nlp/src/main/java/org/matheclipse/nlp/builtin/TextFunctions.java#L554)
