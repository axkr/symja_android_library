package org.matheclipse.core.system;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;

/** Tests for NumericArray functions */
public class NumericArrayTest extends ExprEvaluatorTestCase {

  @Test
  public void testAutomaticNumericArray() {
    check("NumericArrayType(NumericArray({{1.0, 2.0}, {3.0, 4.0}}))", "Real64");
    check("Normal(NumericArray({{0.1, 2.0}, {3.0, 4.0}}))", "{{0.1,2.0},{3.0,4.0}}");
    check("NumericArrayType(NumericArray({1, 255}))", "UnsignedInteger8");
    check("NumericArrayType(NumericArray({-1, 127}))", "Integer8");
    check("NumericArrayType(NumericArray({-1, 255}))", "Integer16");
    check("NumericArrayType(NumericArray({256, 65535}, Automatic))", "UnsignedInteger16");
    check("NumericArrayType(NumericArray({0, 2^63}))", "UnsignedInteger64");
    check("NumericArrayType(NumericArray({1, 2.0}))", "Real64");
    check("NumericArrayType(NumericArray({1.0, I}))", "ComplexReal64");
    check("NumericArrayType(NumericArray({1.0, 1/2}))", "Real64");
    check("NumericArrayType(NumericArray(NumericArray({1.0}, \"Real32\")))", "Real32");
    check("Normal(NumericArray(ByteArray({0, 255})))", "{0,255}");
    check("Normal(NumericArray(SparseArray({1, 0, 2})))", "{1,0,2}");
    check("NumericArray({})", "{}");
    check("NumericArrayQ(Quiet(NumericArray({1.0, 1/3})))", "False");
    check("NumericArrayQ(Quiet(NumericArray({1.0, Pi})))", "False");
    check("NumericArrayQ(Quiet(NumericArray({{1, 2}, {3}})))", "False");
    check("Normal(BinaryDeserialize(BinarySerialize(NumericArray({{0.1, 2.0}}))))",
        "{{0.1,2.0}}");
  }

  @Test
  public void testComplexNumericArrayOfHigherRank() {
    check("Normal(NumericArray({{3.0, I}, {4.0, 5.0}}))", "{{3.0,I*1.0},{4.0,5.0}}");
    check("Normal(NumericArray({{3.0, 4.0}, {I, 5.0}}, \"ComplexReal64\"))",
        "{{3.0,4.0},{I*1.0,5.0}}");
    check("Dimensions(NumericArray({{{3.0+I}}, {{4}}}))", "{2,1,1}");
  }

  @Test
  public void testNumericArrayExpressionJSON() {
    check("ExportString(NumericArray({{1.0,2.0},{3.0,4.0}}, \"Real64\"), \"ExpressionJSON\")",
        "[\"NumericArray\",[\"List\",[\"List\",1.0,2.0],[\"List\",3.0,4.0]],\"'Real64'\"]");
    check("ExportString(f(NumericArray({0,255}, \"UnsignedInteger8\")), \"ExpressionJSON\")",
        "[\"f\",[\"NumericArray\",[\"List\",0,255],\"'UnsignedInteger8'\"]]");
    check("a = NumericArray({{{1.0,2.0,3.0}},{{4.0,5.0,6.0}}}, \"Real64\"); "
        + "b = ImportString(ExportString(a, \"ExpressionJSON\"), \"ExpressionJSON\"); "
        + "{Normal(a) === Normal(b), Dimensions(b), NumericArrayType(b)}",
        "{True,{2,1,3},Real64}");
    check("a = NumericArray({{0,255}}, \"UnsignedInteger8\"); "
        + "b = ImportByteArray(ExportByteArray(<|\"data\" -> a|>, \"ExpressionJSON\"), "
        + "\"ExpressionJSON\")[\"data\"]; "
        + "{Normal(b) === Normal(a), Dimensions(b), NumericArrayType(b)}",
        "{True,{1,2},UnsignedInteger8}");
    check("a = NumericArray({1.0+2.0*I}, \"ComplexReal64\"); "
        + "ImportString(ExportString(a, \"ExpressionJSON\"), \"ExpressionJSON\") === a", "True");
  }

  @Test
  public void testNumericArrayWXFMultiByteDimensions() {
    check("Take(Normal(BinarySerialize(NumericArray(ConstantArray(1.0,{2,2080,3}), \"Real64\"))),9)",
        "{56,58,194,35,3,2,160,16,3}");
    check("Table(Dimensions(BinaryDeserialize(BinarySerialize("
        + "NumericArray(ConstantArray(1.0,{2,n,3}), \"Real64\")))),{n,{127,128,255,256,2080}})",
        "{{2,127,3},{2,128,3},{2,255,3},{2,256,3},{2,2080,3}}");
    check("a = NumericArray(Table(100000.0*i+10*j+k,{i,2},{j,2080},{k,3}), \"Real64\"); "
        + "Normal(BinaryDeserialize(BinarySerialize(a))) === Normal(a)", "True");
  }

  @Test
  public void testArrayDepth() {
    check("ArrayDepth({{1, 2}, SparseArray({3, 4}), NumericArray({5, 6}, \"Integer32\")})", //
        "2");
    check("ArrayDepth({{1, 2}, SparseArray({3, 4})  })", //
        "2");
  }

  @Test
  public void testNumericArrayQ() {
    check(
        "NumericArrayQ(NumericArray(SparseArray({{1, 1} -> 1, {2, 2} -> 2, {3, 3} -> 3, {4, 4} -> 4}), \"Integer32\") )", //
        "True");
    check(
        "NumericArrayQ(NumericArray({{7,2,0,1,10},{3,6,4,5,10},{7,9,2,9,3},{1,2,5,9,8},{4,6,8,3,0}}, \"Integer32\"))", //
        "True");
  }

  @Test
  public void testNumericArrayType() {
    check(
        "NumericArrayType(NumericArray(SparseArray({{1, 1} -> 1, {2, 2} -> 2, {3, 3} -> 3, {4, 4} -> 4}), \"Integer32\") )", //
        "Integer32");
  }

  @Test
  public void testUnsignedInteger8() {
    check("NumericArray({{0, 2}, {3, 2^8-1}}, \"UnsignedInteger8\")// Normal", //
        "{{0,2},{3,255}}");
  }

  @Test
  public void testByteArrayInteger8() {
    check("na=NumericArray({{1, 2, 3, 4} ,{5,6,7,8}}, \"UnsignedInteger8\")", //
        "NumericArray(Type: UnsignedInteger8 Dimensions: {2,4})");
    // Take: Cannot take positions 1 through 3 in {{1,2,3,4},{5,6,7,8}}.
    check("Take({{1, 2, 3, 4} ,{5,6,7,8}},{1,3})", //
        "Take({{1,2,3,4},{5,6,7,8}},{1,3})");
    check("Take(na,{1,3})", //
        "Take(NumericArray(Type: UnsignedInteger8 Dimensions: {2,4}),{1,3})");

    check("Take(na,{2})", //
        "NumericArray(Type: UnsignedInteger8 Dimensions: {1,4})");
    check("Take(na,{2}) //Normal", //
        "{{5,6,7,8}}");


    check("na=NumericArray(ByteArray({1, 2, 3, 4}), \"UnsignedInteger8\")  ", //
        "NumericArray(Type: UnsignedInteger8 Dimensions: {4})");
    check("na // Normal", //
        "{1,2,3,4}");

    check("NumericArray(ByteArray({1, 2, 3, 255}), \"Integer8\") // Normal", //
        "NumericArray({1,2,3,255},Integer8)");
    check("NumericArray(ByteArray({1, 2, 3, 255}), \"Integer16\")", //
        "NumericArray(Type: Integer16 Dimensions: {4})");
  }

  @Test
  public void testUnsignedInteger16() {
    check("NumericArray({{0, 2}, {3, 2^16-1}}, \"UnsignedInteger16\")// Normal", //
        "{{0,2},{3,65535}}");
  }

  @Test
  public void testUnsignedInteger32() {
    check("NumericArray({{0, 2}, {3, 2^32-1}}, \"UnsignedInteger32\")// Normal", //
        "{{0,2},{3,4294967295}}");
  }

  @Test
  public void testUnsignedInteger64() {
    check("NumericArray({{0, 2}, {3, 2^64-1}}, \"UnsignedInteger64\")// Normal", //
        "{{0,2},{3,18446744073709551615}}");
  }

  @Test
  public void testInteger16() {
    check("NumericArray( { } , \"Integer16\") ", //
        "{}");
  }

  @Test
  public void testInteger32() {
    check(
        "NumericArray(SparseArray({{1, 1} -> 1, {2, 2} -> 2, {3, 3} -> 3, {4, 4} -> 4}), \"Integer32\") // Normal", //
        "{{1,0,0,0},{0,2,0,0},{0,0,3,0},{0,0,0,4}}");
    check(
        "NumericArray({{7,2,0,1,10},{3,6,4,5,10},{7,9,2,9,3},{1,2,5,9,8},{4,6,8,3,0}}, \"Integer32\") // Normal", //
        "{{7,2,0,1,10},{3,6,4,5,10},{7,9,2,9,3},{1,2,5,9,8},{4,6,8,3,0}}");
  }

  @Test
  public void testInteger64() {
    check(
        "NumericArray({{7,2,0,1,10},{3,6,4,5,10},{7,9,2,9,3},{1,2^40-1,5,9,8},{4,6,8,3,0}}, \"Integer64\") // Normal", //
        "{{7,2,0,1,10},{3,6,4,5,10},{7,9,2,9,3},{1,1099511627775,5,9,8},{4,6,8,3,0}}");
  }

  @Test
  public void testReal32() {
    check("n32=NumericArray(" //
        + "{{0.71816,0.985858,0.462604,0.873427,0.837309}," //
        + "{0.248652,0.308832,0.159069,0.89764,0.879546}," //
        + "{0.285534,0.0789913,0.582489,0.635672,0.260148}," //
        + "{0.405098,0.627613,0.685662,0.767928,0.941469}," //
        + "{0.0446911,0.990178,0.765964,0.893501,0.35334}}, " //
        + "\"Real32\")", //
        "NumericArray(Type: Real32 Dimensions: {5,5})");
    // check("n32 // Normal", //
    // "{{0.71816,0.985858,0.462604,0.873427,0.837309},"
    // + "{0.248652,0.308832,0.159069,0.89764,0.879546},"
    // + "{0.285534,0.0789913,0.582489,0.635672,0.260148},"
    // + "{0.405098,0.627613,0.685662,0.767928,0.941469},"
    // + "{0.0446911,0.990178,0.765964,0.893501,0.35334}}");
    check("n32[[2]]", //
        "NumericArray(Type: Real32 Dimensions: {5})");
    check("n32[[2]]//Normal", //
        "{0.248652,0.308832,0.159069,0.89764,0.879546}");
    check("Rest(n32)", //
        "NumericArray(Type: Real32 Dimensions: {4,5})");
    check("Rest(n32) // Normal", //
        "{{0.248652,0.308832,0.159069,0.89764,0.879546}," //
            + "{0.285534,0.0789913,0.582489,0.635672,0.260148}," //
            + "{0.405098,0.627613,0.685662,0.767928,0.941469}," //
            + "{0.0446911,0.990178,0.765964,0.893501,0.35334}}"); //
    check("Most(n32)", //
        "NumericArray(Type: Real32 Dimensions: {4,5})");
    check("Most(n32) // Normal", //
        "{{0.71816,0.985858,0.462604,0.873427,0.837309},"//
            + "{0.248652,0.308832,0.159069,0.89764,0.879546},"//
            + "{0.285534,0.0789913,0.582489,0.635672,0.260148},"//
            + "{0.405098,0.627613,0.685662,0.767928,0.941469}}");
    check("Length(n32)", //
        "5");
    check("First(n32)", //
        "NumericArray(Type: Real32 Dimensions: {5})");
    check("First(n32) //Normal", //
        "{0.71816,0.985858,0.462604,0.873427,0.837309}");
    check("NumericArray({1, 2, 3, 4}, \"Real32\") // Normal", //
        "{1.0,2.0,3.0,4.0}");
    check("NumericArray({1/3, 2/3}, \"Real32\") // Normal", //
        "{0.333333,0.666667}");

    check("na=NumericArray( {-100, 0, 5, 120}, \"Integer8\")  ", //
        "NumericArray(Type: Integer8 Dimensions: {4})");
    check("NumericArray( na, \"Real32\")", //
        "NumericArray(Type: Real32 Dimensions: {4})");
    check("NumericArray( na, \"Real64\") // Normal ", //
        "{-100.0,0.0,5.0,120.0}");
    check("Dimensions(na)", //
        "{4}");
    check("ArrayDepth(na)", //
        "1");
  }

  @Test
  public void testReal64() {
    check("n64=NumericArray(" //
        + "{0.71816,0.985858,0.462604,0.873427,0.837309}, " //
        + "\"Real64\")", //
        "NumericArray(Type: Real64 Dimensions: {5})");
    check("n64[[2]]", //
        "0.985858");
    check(
        "NumericArray(" + "{{0.71816,0.985858,0.462604,0.873427,0.837309},"
            + "{0.248652,0.308832,0.159069,0.89764,0.879546},"
            + "{0.285534,0.0789913,0.582489,0.635672,0.260148},"
            + "{0.405098,0.627613,0.685662,0.767928,0.941469},"
            + "{0.0446911,0.990178,0.765964,0.893501,0.35334}}, \"Real64\") // Normal", //
        "{{0.71816,0.985858,0.462604,0.873427,0.837309},"
            + "{0.248652,0.308832,0.159069,0.89764,0.879546},"
            + "{0.285534,0.0789913,0.582489,0.635672,0.260148},"
            + "{0.405098,0.627613,0.685662,0.767928,0.941469},"
            + "{0.0446911,0.990178,0.765964,0.893501,0.35334}}");
    check("NumericArray({1/3, 2/3}, \"Real64\") ", //
        "NumericArray(Type: Real64 Dimensions: {2})");
  }

  @Test
  public void testComplexReal32() {
    check("NumericArray({3/7 + 0.6666*I}, \"ComplexReal32\") // Normal", //
        "{0.428571+I*0.6666}");
    check("NumericArray({1/3 + 2/3*I}, \"ComplexReal32\")  ", //
        "NumericArray(Type: ComplexReal32 Dimensions: {1})");
  }

  @Test
  public void testComplexReal64() {
    check("NumericArray({3/7 + 0.6666*I}, \"ComplexReal64\") // Normal", //
        "{0.428571+I*0.6666}");
    check("NumericArray({1/3 + 2/3*I}, \"ComplexReal64\")  ", //
        "NumericArray(Type: ComplexReal64 Dimensions: {1})");
  }

  /** The JUnit setup method */
  @Override
  public void setUp() {
    super.setUp();
    Config.SHORTEN_STRING_LENGTH = 1024;
    Config.MAX_AST_SIZE = 1000000;
    EvalEngine.get().setIterationLimit(50000);
  }

  @AfterEach
  public void tearDown() throws Exception {
    // super.tearDown();
    Config.SHORTEN_STRING_LENGTH = 80;
  }

  /** Two arrays are the same if type, dimensions and values are. */
  @Test
  public void testNumericArraySameQ() {
    check("NumericArray({1,2,3,4},\"Integer8\")===NumericArray({{1,2},{3,4}},\"Integer8\")", //
        "False");
    check("NumericArray({1,255},\"UnsignedInteger8\")===NumericArray({1,255},\"UnsignedInteger8\")", //
        "True");
    check("NumericArray({1,2},\"UnsignedInteger8\")===NumericArray({1,2},\"Integer8\")", //
        "False");
  }

  /** The arrays keep their type in a compressed string, and <code>FullForm</code> has the values. */
  @Test
  public void testNumericArrayCompress() {
    check("Uncompress(Compress({ByteArray({1,2,250}),NumericArray({{1,2},{3,4}},\"UnsignedInteger8\")}))==={ByteArray({1,2,250}),NumericArray({{1,2},{3,4}},\"UnsignedInteger8\")}", //
        "True");
    check("Uncompress(Compress(ByteArray({})))", //
        "ByteArray[0 Bytes]");
    check("FullForm(NumericArray({{1,2}},\"Integer8\"))", //
        "NumericArray(List(List(1, 2)), \"Integer8\")");
    check("FullForm(ByteArray({1,2,3}))", //
        "ByteArray(\"AQID\")");
    // the full form is read back as the same array, also without bytes
    check("FullForm(ByteArray({}))", //
        "ByteArray(\"\")");
    check("{ByteArray(\"\"),ByteArray(\"\")===ByteArray({}),ByteArray(\"AQID\")===ByteArray({1,2,3})}", //
        "{ByteArray[0 Bytes],True,True}");
  }
}
