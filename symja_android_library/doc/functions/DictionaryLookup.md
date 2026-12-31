## DictionaryLookup

```
DictionaryLookup(patt)
DictionaryLookup(patt, n)
DictionaryLookup({"English", patt})
DictionaryLookup()
```

> lists the words of the bundled English dictionary that match a string pattern `patt`, optionally limited to the first `n` matches (`n = 0` means no limit). Without an argument it lists every word. The result is in dictionary order. In a literal string `*` and `@` are wildcards as in `StringMatchQ`. Option: `IgnoreCase`. The list holds the American spellings without acronyms and possessive forms.

### Examples

```
>> DictionaryLookup("zyg" ~~ ___)
{zygote,zygotes,zygotic}

>> DictionaryLookup("cat*", 3)
{cat,cataclysm,cataclysmal}
```

### Related terms
[DictionaryWordQ](DictionaryWordQ.md), [StringMatchQ](StringMatchQ.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DictionaryLookup](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-nlp/src/main/java/org/matheclipse/nlp/builtin/TextFunctions.java#L611)
