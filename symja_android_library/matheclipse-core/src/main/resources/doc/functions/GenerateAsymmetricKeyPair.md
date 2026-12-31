## GenerateAsymmetricKeyPair

```
GenerateAsymmetricKeyPair()
```

> gives a random RSA key pair of 2048 bits as `<|"PrivateKey"->PrivateKey(...), "PublicKey"->PublicKey(...)|>`.

```
GenerateAsymmetricKeyPair(Method -> <|"KeySize" -> n|>)
```

> gives a key pair of `n` bits.

See
* [Wikipedia - RSA (cryptosystem)](https://en.wikipedia.org/wiki/RSA_(cryptosystem))

### Examples

```
>> p = GenerateAsymmetricKeyPair(Method -> <|"KeySize" -> 1024|>);

>> Keys(p)
{PrivateKey,PublicKey}

>> Decrypt(p["PrivateKey"], Encrypt(p["PublicKey"], "message"))
message
```

### Related terms
[GenerateSymmetricKey](GenerateSymmetricKey.md), [Encrypt](Encrypt.md), [Decrypt](Decrypt.md), [GenerateDigitalSignature](GenerateDigitalSignature.md), [VerifyDigitalSignature](VerifyDigitalSignature.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GenerateAsymmetricKeyPair](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/CryptographyFunctions.java#L249)
