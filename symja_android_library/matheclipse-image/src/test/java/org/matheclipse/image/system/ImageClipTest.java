package org.matheclipse.image.system;

import org.junit.jupiter.api.Test;

public class ImageClipTest extends AbstractTestCase {
  @Test
  public void imageDefaultRangeDiffersFromScalarDefault() {
    check("ImageData(Clip(Image({{-2.0,-0.5,0.0,0.5,2.0}},\"Real64\")))",
        "{{0.0,0.0,0.0,0.5,1.0}}");
    check("Clip({-2.0,-0.5,0.0,0.5,2.0})", "{-1,-0.5,0.0,0.5,1}");
  }

  @Test
  public void explicitBoundsAndReplacementValues() {
    check("ImageData(Clip(Image({{-2.0,0.0,0.5,1.0,2.0}},\"Real64\"),"
        + "{0.0,1.0},{0.2,0.8}))", "{{0.2,0.0,0.5,1.0,0.8}}");
    check("ImageData(Clip(Image({{-0.5,0.2,1.5}},\"Real64\"),{-1,2}))",
        "{{-0.5,0.2,1.5}}");
  }

  @Test
  public void clipsAlphaAndPreservesImageProperties() {
    check("ImageData(Clip(Image({{{-0.2,0.5,1.3,1.5}}},\"Real64\"),"
        + "{0.0,0.75},{-0.3,0.8}))", "{{{-0.3,0.5,0.8,0.8}}}");
    check("ImageType(Clip(Image({{0,1}},\"Bit\")))", "Bit");
    // an image of integers clips on its own levels: 0.7 is the level 0 of a Bit image
    check("ImageData(Clip(Image({{0,1}},\"Bit\"),{0.2,0.7}))", "{{0,0}}");
    check("ImageType(Clip(Image({{0,1}},\"Bit\"),{0.2,0.7}))", "Bit");
    check("ImageData(Clip(Image({{0,1}},\"Bit\"),{0.0,1.0}))", "{{0,1}}");
    // values outside of the range of the type end on its first and last level
    check("ImageData(Clip(Image({{0,100,255}},\"Byte\"),{0.2,0.7},{-1,2}),\"Byte\")",
        "{{0,100,255}}");
    check("ImageType(Clip(Image({{0,100,255}},\"Byte\"),{0.2,0.7},{-1,2}))", "Byte");
    // 0.6*255 is 152.99999999999997, still the level 153
    check("ImageData(Clip(Image({{200,255}},\"Byte\"),{0.0,0.6}),\"Byte\")", "{{153,153}}");
    // bounds and values are floored, not rounded, to the levels
    check("ImageData(Clip(Image({{0,1}},\"Bit\"),{0.2,0.7},{0.9,0.95}))", "{{0,0}}");
    check("ImageData(Clip(Image({{0,1}},\"Bit\"),{0.6,1.0}))", "{{0,1}}");
    check("ImageData(Clip(Image({{0,1}},\"Bit\"),{0.0,0.99},{0.0,1.0}))", "{{0,1}}");
    check("ImageData(Clip(Image({{10,200}},\"Byte\"),{0.1,0.7019},{0.0,0.70195}),\"Byte\")",
        "{{0,178}}");
    check("ImageData(Clip(Image({{10,200}},\"Byte\"),{0.1,0.5},{0.0,0.49999}),\"Byte\")",
        "{{0,127}}");
    check("ImageType(Clip(Image({{0.2}},\"Real64\")))", "Real64");
    check("ImageData(Clip(Image({{0,100,255}},\"Byte\"),{0.2,0.7}),\"Byte\")",
        "{{51,100,178}}");
    check("ImageDimensions(Clip(Image({{0.2,0.5}},ColorSpace->\"Grayscale\")))", "{2,1}");
    check("ImageColorSpace(Clip(Image({{0.2,0.5}},ColorSpace->\"Grayscale\")))", "Grayscale");
  }

  @Test
  public void listOfImagesAndInvalidBounds() {
    check("ImageData(First(Clip({Image({{-0.5,1.5}})})))", "{{0.0,1.0}}");
    check("Head(Clip(Image({{0.2}}),{1,0}))", "Clip");
    check("Head(Clip(Image({{0.2}}),{a,1}))", "Clip");
    check("Head(Clip(Image({{0.2}}),{0,1},{a,1}))", "Clip");
  }

  @Test
  public void recurrentImageArithmeticUpdatesTheField() {
    check("f=Image({{0.05,0.5,0.95}},\"Real64\");"
        + "Table(f=Clip(f+0.1*ImageApply(1&,f),{0.0,1.0}),{3});"
        + "Round(100*ImageData(f))", "{{35,80,100}}");
  }
}
