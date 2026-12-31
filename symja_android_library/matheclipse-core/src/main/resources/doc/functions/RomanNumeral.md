## RomanNumeral

```
RomanNumeral(positive-int-value) 
```

> converts the given `positive-int-value` to a roman numeral string.


See
* [Wikipedia - Roman numerals](https://en.wikipedia.org/wiki/Roman_numerals)
* [Unicode Number Forms - Archaic Roman Numerals](http://www.unicode.org/charts/PDF/U2150.pdf)

### Examples

```
>> RomanNumeral({4548,3267,3603,1929,2575,746,666,4108,1457,3828}) 
{MↁDXLVIII,MMMCCLXVII,MMMDCIII,MCMXXIX,MMDLXXV,DCCXLVI,DCLXVI,MↁCVIII,MCDLVII,MMMDCCCXXVIII}
```

Zeros are represented by `N`

```
>> RomanNumeral(0) 
N
```

The number of letters in the Roman numerals from `1` to `20`: [OEIS - A006968](https://oeis.org/A006968)

```
>> Table(StringLength(RomanNumeral(n)), {n, 1, 20})
{1,2,3,2,1,2,3,4,2,1,2,3,4,3,2,3,4,5,3,2}
```

### Related terms 
[FromRomanNumeral](FromRomanNumeral.md) 

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of RomanNumeral](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/OutputFunctions.java#L853) 
