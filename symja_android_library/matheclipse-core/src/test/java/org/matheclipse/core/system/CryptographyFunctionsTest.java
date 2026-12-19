package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Tests for <code>GenerateSymmetricKey</code>, <code>GenerateAsymmetricKeyPair</code>,
 * <code>Encrypt</code>, <code>Decrypt</code>, <code>GenerateDigitalSignature</code> and
 * <code>VerifyDigitalSignature</code>.
 */
public class CryptographyFunctionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testGenerateSymmetricKey() {
    check("k=GenerateSymmetricKey();{Head(k), Keys(k[[1]]), Length(Normal(k[[1]][\"Key\"]))}", //
        "{SymmetricKey,{Cipher,BlockMode,Key,InitializationVector},32}");
    check("k=GenerateSymmetricKey(\"my password\");{Head(k), Length(Normal(k[[1]][\"Salt\"]))}", //
        "{SymmetricKey,16}");
  }

  @Test
  public void testEncryptDecryptSymmetric() {
    check("k=GenerateSymmetricKey();e=Encrypt(k,\"some text\");{Head(e),Keys(e[[1]]),Decrypt(k,e)}", //
        "{EncryptedObject,{Data,InitializationVector,OriginalForm},some text}");
    check("k=GenerateSymmetricKey();Decrypt(k,Encrypt(k,g(y,{3,-5/7},\"t\")))", //
        "g(y,{3,-5/7},t)");
    check("k=GenerateSymmetricKey();b=ByteArray({7,0,200});Decrypt(k,Encrypt(k,b))===b", //
        "True");
    check("k=GenerateSymmetricKey();Decrypt(k,Encrypt(k,\"\"))", //
        "");
    // a different key
    check("Decrypt(GenerateSymmetricKey(),Encrypt(GenerateSymmetricKey(),\"abc\"))", //
        "$Failed");
    check("e=Encrypt(\"pass phrase\",{4,5,6});{Decrypt(\"pass phrase\",e),Decrypt(\"other\",e)}", //
        "{{4,5,6},$Failed}");
    check("Encrypt(x,\"text\")", //
        "Encrypt(x,text)");
  }

  @Test
  public void testDecryptStringOfMalformedBytes() {
    // a wrong key can pass the check of the padding: bytes which are no UTF-8 are no string
    String reread = "k=GenerateSymmetricKey();a=Encrypt(k,ByteArray(%s))[[1]];"
        + "Decrypt(k,EncryptedObject(<|\"Data\"->a[\"Data\"],"
        + "\"InitializationVector\"->a[\"InitializationVector\"],\"OriginalForm\"->String|>))";
    check(String.format(reread, "{200,0,255}"), //
        "$Failed");
    check(String.format(reread, "{97,195,164}"), //
        "a\u00e4");
  }

  @Test
  public void testEncryptDecryptAsymmetric() {
    check("p=GenerateAsymmetricKeyPair(Method-><|\"KeySize\"->1024|>);"
        + "{Keys(p),Head(p[\"PublicKey\"]),Keys(p[\"PrivateKey\"][[1]])}", //
        "{{PrivateKey,PublicKey},PublicKey,{Type,Padding,PublicExponent,PublicModulus,PrivateExponent}}");
    check("p=GenerateAsymmetricKeyPair(Method-><|\"KeySize\"->1024|>);"
        + "Decrypt(p[\"PrivateKey\"],Encrypt(p[\"PublicKey\"],\"message\"))", //
        "message");
    // data longer than one RSA block
    check("p=GenerateAsymmetricKeyPair(Method-><|\"KeySize\"->1024|>);"
        + "Decrypt(p[\"PrivateKey\"],Encrypt(p[\"PublicKey\"],Range(200)))===Range(200)", //
        "True");
  }

  @Test
  public void testDigitalSignature() {
    check("p=GenerateAsymmetricKeyPair(Method-><|\"KeySize\"->1024|>);"
        + "sig=GenerateDigitalSignature({u,v},p[\"PrivateKey\"]);"
        + "{Head(sig),VerifyDigitalSignature({{u,v},sig},p[\"PublicKey\"]),"
        + "VerifyDigitalSignature({{u,w},sig},p[\"PublicKey\"])}", //
        "{DigitalSignature,True,False}");
    // the public key of another pair
    check("p=GenerateAsymmetricKeyPair(Method-><|\"KeySize\"->1024|>);"
        + "q=GenerateAsymmetricKeyPair(Method-><|\"KeySize\"->1024|>);"
        + "VerifyDigitalSignature({\"text\",GenerateDigitalSignature(\"text\",p[\"PrivateKey\"])},q[\"PublicKey\"])", //
        "False");
  }
}
