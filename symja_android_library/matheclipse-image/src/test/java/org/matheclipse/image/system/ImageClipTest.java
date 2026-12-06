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
