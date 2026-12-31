## DictionaryWordQ

```
DictionaryWordQ(word)
```

> gives `True` if `word` is in the English dictionary as written there, capitalized or in capitals. With `IgnoreCase -> True` any case matches. British spellings and the possessive `word's` of a word count too. The dictionary is the list of size 60 of the English Speller Database (SCOWL) by Kevin Atkinson: about 90000 American spellings, which `DictionaryLookup` lists, and 3700 British spellings and common variants.

### Examples

```
>> {DictionaryWordQ("apple"), DictionaryWordQ("APPLE"), DictionaryWordQ("aPPle"), DictionaryWordQ("paris"), DictionaryWordQ("Paris")}
{True,True,False,False,True}

>> {DictionaryWordQ("colour"), DictionaryWordQ("dog's")}
{True,True}
```

### Related terms
[DictionaryLookup](DictionaryLookup.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DictionaryWordQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-nlp/src/main/java/org/matheclipse/nlp/builtin/TextFunctions.java#L675)
