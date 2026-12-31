## IntegerName

```
IntegerName(integer-number)
```

> gives the spoken number string of `integer-number` in language `English`.

```
IntegerName(integer-number, "language")
```

> gives the spoken number string of `integer-number` in language `language`.

See
* [Wikipedia - Integer](https://en.wikipedia.org/wiki/Integer)

### Examples

```
>> IntegerName(0) 
zero

>> IntegerName(42) 
forty-two

>> IntegerName(-42)
minus forty-two

>> IntegerName(-123007,"German")
minus einhundertdreiundzwanzigtausendsieben
				
>> IntegerName(123007,"Spanish") 
ciento veintitrés mil siete
```

The number of letters in the English names of the numbers from `0` to `20`: [OEIS - A005589](https://oeis.org/A005589)

```
>> Table(StringLength(IntegerName(n)), {n, 0, 20})
{4,3,3,5,4,4,3,5,5,4,3,6,6,8,8,7,7,9,8,8,6}
```

### Github

* [Implementation of IntegerName](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-nlp/src/main/java/org/matheclipse/nlp/builtin/IntegerName.java#L60) 
