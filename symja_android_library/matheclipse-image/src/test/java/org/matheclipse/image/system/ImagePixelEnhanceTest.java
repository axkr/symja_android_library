package org.matheclipse.image.system;

import org.junit.jupiter.api.Test;

/**
 * Pixel positions and levels, blurring, sharpening, edges, colour balance, dominant colours,
 * collages, perimeters, pruning and hole filling.
 */
public class ImagePixelEnhanceTest extends AbstractTestCase {

  private static final String IMG = "img1=Image({{0,0.25,0.5},{0.75,1,0.5}});";

  @Test
  public void testPixelValue() {
    // columns from the left, rows from the bottom
    check(IMG + "{PixelValue(img1,{1,1}), PixelValue(img1,{2,2}), PixelValue(img1,{{3,1},{1,2}}), "
        + "PixelValue(img1,{2,1},\"Byte\")}", //
        "{0.75,0.25,{0.5,0.0},255}");
    // outside of the image
    check(IMG + "PixelValue(img1,{5,5})", //
        "0.0");
    check(IMG + "{PixelValuePositions(img1,0.5), PixelValuePositions(img1,1), "
        + "PixelValuePositions(img1,0.6,0.15)}", //
        "{{{3,2},{3,1}},{{2,1}},{{3,2},{1,1},{3,1}}}");
  }

  @Test
  public void testBinaryImageQ() {
    check("{BinaryImageQ(Binarize(Image({{0,0.7}}))), BinaryImageQ(Image({{0,1}})), "
        + "BinaryImageQ(Image({{0,1}},\"Bit\")), BinaryImageQ(Image({{{0,1,1}}},\"Bit\")), BinaryImageQ(x)}", //
        "{True,False,True,False,False}");
  }

  @Test
  public void testImageLevels() {
    check(IMG + "{ImageLevels(img1,4), Take(ImageLevels(img1),2)}", //
        "{{{0.0,1},{0.25,1},{0.5,2},{0.75,2}},{{0.0,1},{0.00390625,0}}}");
    // 256 bins in 0 ... 1 for bytes too, levels 0 and 1 for a binary image
    check("{Take(ImageLevels(Image({{0,255,3}},\"Byte\")),4), Length(ImageLevels(Image({{0,255,3}},\"Byte\"))), "
        + "ImageLevels(Image({{0,1,1}},\"Bit\"))}", //
        "{{{0.0,1},{0.00390625,0},{0.0078125,0},{0.0117188,1}},256,{{0,1},{1,2}}}");
    // samples beyond 0 ... 1 count in the first and the last bin
    check("ImageLevels(Image({{-0.5,0.2,1.5}}),2)", //
        "{{0.0,2},{0.5,1}}");
    // a colour image gives the levels of every channel
    check("Map(Length, ImageLevels(Image({{{0.1,0.2,0.3}}}), 2))", //
        "{2,2,2}");
    check(IMG + "Head(ImageHistogram(img1))", //
        "Graphics");
  }

  @Test
  public void testBlurSharpen() {
    // the Gaussian filter of the radius
    check("ImageData(Blur(Image({{0,0,0,1,1,1}}),1))", //
        "{{0.0,0.0,0.0993805,0.90062,1.0,1.0}}");
    check("ImageData(Blur(Image({{0,0,0,0,1,1,1,1}})))", //
        "{{0.0,0.0,0.0508822,0.262721,0.737279,0.949118,1.0,1.0}}");
    check("ImageType(Blur(Image({{0,255}},\"Byte\")))", //
        "Byte");
    // a wide kernel smooths the step into the middle values; an even step stays symmetric
    check("d = Flatten(ImageData(Blur(Image({{0,0,0,1,1,1}}),60))); "
        + "{AllTrue(d, 0 < # < 1 &), Abs(d[[3]] + d[[4]] - 1) < 10^-12}", //
        "{True,True}");
    // a radius beyond 10000 is refused
    check("Head(Blur(Image({{0,1}}),10^9))", //
        "Blur");
    // the image plus twice its difference to the blur
    check("ImageData(Sharpen(Image({{0,0,0,1,1,1}}),1))", //
        "{{0.0,0.0,-0.198761,1.19876,1.0,1.0}}");
    check("ImageData(Sharpen(Image({{0,0,0,1,1,1}})))", //
        "{{0.0,-0.101764,-0.525441,1.52544,1.10176,1.0}}");
  }

  @Test
  public void testEdgeDetect() {
    // a step between the fourth and the fifth column is marked once
    check("ImageData(EdgeDetect(Image(Table(If(j>4,1,0),{k,3},{j,8}))))", //
        "{{0,0,0,0,1,0,0,0},{0,0,0,0,1,0,0,0},{0,0,0,0,1,0,0,0}}");
    check("{ImageType(EdgeDetect(Image({{0,1}}))), Total(ImageData(EdgeDetect(Image({{0.5,0.5},{0.5,0.5}}))),2)}", //
        "{Bit,0}");
  }

  @Test
  public void testColorBalance() {
    // the Bradford adaptation which takes the first colour to the second
    check("ImageData(ColorBalance(Image({{{0.2,0.4,0.6},{0.4,0.4,0.4}}}),"
        + "RGBColor(0.5,0.5,1)->RGBColor(0.5,0.5,0.5)))", //
        "{{{0.205985,0.393128,0.282162},{0.381472,0.389216,0.153691}}}");
    // the mean colour becomes the grey of its luminance
    check("ImageData(ColorBalance(Image({{{0.2,0.4,0.6},{0.4,0.8,0.4}}})))", //
        "{{{0.372278,0.358153,0.647189},{0.71967,0.729314,0.447027}}}");
    // a greyscale image gives a colour image with the same greys
    check("ImageData(ColorBalance(Image({{0.2,0.6}})))", //
        "{{{0.2,0.2,0.2},{0.6,0.6,0.6}}}");
  }

  @Test
  public void testDominantColors() {
    String img = "Image({{{1,0,0},{1,0,0},{0,0,1}},{{1,0,0},{0,0,1},{1,1,1}}})";
    check("DominantColors(" + img + ")", //
        "{RGBColor(1.0,0.0,0.0),RGBColor(0.0,0.0,1.0),RGBColor(1.0,1.0,1.0)}");
    check("DominantColors(" + img + ",2,{\"Color\",\"Count\",\"Coverage\"})", //
        "{{RGBColor(1.0,0.0,0.0),3,0.5},{RGBColor(0.0,0.0,1.0),2,0.333333}}");
    // the mean of the samples, not of their 8 bit levels
    check("DominantColors(Image({{0.1,0.1,0.9}}))", //
        "{RGBColor(0.1,0.1,0.1),RGBColor(0.9,0.9,0.9)}");
  }

  @Test
  public void testImageCollage() {
    check("ImageDimensions(ImageCollage({Image(ConstantArray(0.5,{10,20})),"
        + "Image(ConstantArray(0.2,{20,10})),Image(ConstantArray(0.9,{10,10}))}))", //
        "{50,70}");
    check("c=ImageCollage({Image(ConstantArray(0.5,{4,4})),Image(ConstantArray(0.2,{4,4}))}); "
        + "{ImageDimensions(c), ImageChannels(c), ImageData(c)[[1]]}", //
        "{{8,4},1,{0.5,0.5,0.5,0.5,0.2,0.2,0.2,0.2}}");
  }

  @Test
  public void testMorphologicalPerimeter() {
    check("MorphologicalPerimeter({{0,0,0,0,0},{0,1,1,1,0},{0,1,1,1,0},{0,1,1,1,0},{0,0,0,0,0}})", //
        "{{0,0,0,0,0},\n" + " {0,1,1,1,0},\n" + " {0,1,0,1,0},\n" + " {0,1,1,1,0},\n"
            + " {0,0,0,0,0}}");
    // the outside of the image is background
    check("MorphologicalPerimeter({{1,1,1},{1,1,1},{1,1,1}})", //
        "{{1,1,1},\n" + " {1,0,1},\n" + " {1,1,1}}");
    // a background pixel at a corner counts
    check("MorphologicalPerimeter({{0,0,0,0,0},{0,0,1,0,0},{0,1,1,1,0},{0,0,1,0,0},{0,0,0,0,0}})"
        + "=={{0,0,0,0,0},{0,0,1,0,0},{0,1,1,1,0},{0,0,1,0,0},{0,0,0,0,0}}", //
        "True");
    check("MorphologicalPerimeter({{0.2,0.7,0.7},{0.2,0.7,0.7}},0.5)", //
        "{{0,1,1},\n" + " {0,1,1}}");
  }

  @Test
  public void testPruning() {
    // the end pixels are removed until nothing changes
    check("Pruning({{0,0,0,0,0,0,0},{0,1,1,1,1,1,0},{0,0,0,1,0,0,0},{0,0,0,0,0,0,0}})"
        + "=={{0,0,0,0,0,0,0},{0,0,0,1,0,0,0},{0,0,0,0,0,0,0},{0,0,0,0,0,0,0}}", //
        "True");
    check("Pruning({{0,0,0,0},{0,1,1,1},{0,0,0,0}})=={{0,0,0,0},{0,0,1,0},{0,0,0,0}}", //
        "True");
    String cross = "{{0,0,0,0,0,0,0,0},{1,1,1,1,1,1,1,1},{0,0,0,0,1,0,0,0},{0,0,0,0,1,0,0,0},"
        + "{0,0,0,0,1,0,0,0}}";
    check("Pruning(" + cross + ",2)=={{0,0,0,0,0,0,0,0},{0,0,1,1,1,1,0,0},{0,0,0,0,1,0,0,0},"
        + "{0,0,0,0,0,0,0,0},{0,0,0,0,0,0,0,0}}", //
        "True");
    // a line of two pixels stays
    check("{Pruning(" + cross + ",3)==Pruning(" + cross + ",Infinity), Total(Pruning(" + cross
        + ",Infinity),2)}", //
        "{True,2}");
  }

  @Test
  public void testFillingTransform() {
    check("ImageData(FillingTransform(Image({{0,0,0,0,0},{0,1,1,1,0},{0,1,0,1,0},{0,1,1,1,0},"
        + "{0,0,0,0,0}},\"Bit\")))", //
        "{{0,0,0,0,0},{0,1,1,1,0},{0,1,1,1,0},{0,1,1,1,0},{0,0,0,0,0}}");
    // a basin is filled up to the lowest point of its rim
    check("ImageData(FillingTransform(Image({{0.5,0.5,0.5,0.5},{0.5,0.1,0.2,0.5},{0.5,0.5,0.4,0.5}})))", //
        "{{0.5,0.5,0.5,0.5},\n" + " {0.5,0.4,0.4,0.5},\n" + " {0.5,0.5,0.4,0.5}}");
    // a diagonal gap closes the hole unless corner neighbours connect
    check("{ImageData(FillingTransform(Image({{0,1,0},{1,0,1},{0,1,0}},\"Bit\")))=={{0,1,0},{1,1,1},{0,1,0}}, "
        + "ImageData(FillingTransform(Image({{0,1,0},{1,0,1},{0,1,0}},\"Bit\"),CornerNeighbors->True))"
        + "=={{0,1,0},{1,0,1},{0,1,0}}}", //
        "{True,True}");
    check("FillingTransform({{0,1},{1,0}})", //
        "FillingTransform({{0,1},{1,0}})");
  }
}
