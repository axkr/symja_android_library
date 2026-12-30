## GenerateDigitalSignature

```
GenerateDigitalSignature(expr, privateKey)
```

> signs the SHA-256 hash of `expr` with the RSA `privateKey` and gives a `DigitalSignature(<|"Type"->"RSA", "HashingMethod"->"SHA256", "Signature"->ByteArray(...)|>)`.

See
* [Wikipedia - Digital signature](https://en.wikipedia.org/wiki/Digital_signature)

### Examples

```
>> p = GenerateAsymmetricKeyPair(Method -> <|"KeySize" -> 1024|>);

>> sig = GenerateDigitalSignature({u, v}, p["PrivateKey"]);

>> {Head(sig), VerifyDigitalSignature({{u, v}, sig}, p["PublicKey"])}
{DigitalSignature,True}
```

### Related terms
[GenerateSymmetricKey](GenerateSymmetricKey.md), [GenerateAsymmetricKeyPair](GenerateAsymmetricKeyPair.md), [Encrypt](Encrypt.md), [Decrypt](Decrypt.md), [VerifyDigitalSignature](VerifyDigitalSignature.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GenerateDigitalSignature](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/CryptographyFunctions.java#L465)
